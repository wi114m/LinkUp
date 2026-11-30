//go:build windows

package main

import (
	"os"
	"os/exec"
	"path/filepath"
	"strings"
	"syscall"
	"unsafe"

	"golang.org/x/sys/windows"
	"golang.org/x/sys/windows/registry"
)

var (
	user32   = windows.NewLazySystemDLL("user32.dll")
	shell32  = windows.NewLazySystemDLL("shell32.dll")
	ole32    = windows.NewLazySystemDLL("ole32.dll")
	dwmapi   = windows.NewLazySystemDLL("dwmapi.dll")
	advapi32 = windows.NewLazySystemDLL("advapi32.dll")
	kernel32 = windows.NewLazySystemDLL("kernel32.dll")

	pSetWindowLongPtrW     = user32.NewProc("SetWindowLongPtrW")
	pGetWindowLongPtrW     = user32.NewProc("GetWindowLongPtrW")
	pSetWindowPos          = user32.NewProc("SetWindowPos")
	pGetDpiForWindow       = user32.NewProc("GetDpiForWindow")
	pGetSystemMetrics      = user32.NewProc("GetSystemMetrics")
	pReleaseCapture        = user32.NewProc("ReleaseCapture")
	pSendMessageW          = user32.NewProc("SendMessageW")
	pShowWindow            = user32.NewProc("ShowWindow")
	pMessageBoxW           = user32.NewProc("MessageBoxW")
	pSetForegroundWindow   = user32.NewProc("SetForegroundWindow")
	pGetUserDefaultUILang  = kernel32.NewProc("GetUserDefaultUILanguage")
	pSHBrowseForFolderW    = shell32.NewProc("SHBrowseForFolderW")
	pSHGetPathFromIDListW  = shell32.NewProc("SHGetPathFromIDListW")
	pCoTaskMemFree         = ole32.NewProc("CoTaskMemFree")
	pDwmSetWindowAttribute = dwmapi.NewProc("DwmSetWindowAttribute")
	pRegDeleteTreeW        = advapi32.NewProc("RegDeleteTreeW")
)

const (
	gwlStyle        = ^uintptr(15) // -16
	wsPopup         = 0x80000000
	wsVisible       = 0x10000000
	wsClipChildren  = 0x02000000
	wsSysMenu       = 0x00080000
	wsMinimizeBox   = 0x00020000
	swpNoZOrder     = 0x0004
	swpFrameChanged = 0x0020
	wmNcLButtonDown = 0x00A1
	htCaption       = 2
	swMinimize      = 6
)

// frameless прибирає системну рамку, ставить розмір у логічних пікселях (з урахуванням DPI),
// центрує вікно й вмикає заокруглені кути Windows 11.
func frameless(hwnd uintptr, w, h int) {
	pSetWindowLongPtrW.Call(hwnd, gwlStyle, wsPopup|wsVisible|wsClipChildren|wsSysMenu|wsMinimizeBox)
	dpi := uintptr(96)
	if pGetDpiForWindow.Find() == nil {
		if d, _, _ := pGetDpiForWindow.Call(hwnd); d != 0 {
			dpi = d
		}
	}
	pw := int(uintptr(w) * dpi / 96)
	ph := int(uintptr(h) * dpi / 96)
	sw, _, _ := pGetSystemMetrics.Call(0)
	sh, _, _ := pGetSystemMetrics.Call(1)
	x := (int(sw) - pw) / 2
	y := (int(sh) - ph) / 2
	pSetWindowPos.Call(hwnd, 0, uintptr(x), uintptr(y), uintptr(pw), uintptr(ph), swpNoZOrder|swpFrameChanged)
	if pDwmSetWindowAttribute.Find() == nil {
		pref := uint32(2) // DWMWCP_ROUND
		pDwmSetWindowAttribute.Call(hwnd, 33, uintptr(unsafe.Pointer(&pref)), 4)
	}
	pSetForegroundWindow.Call(hwnd)
}

func startDrag(hwnd uintptr) {
	pReleaseCapture.Call()
	pSendMessageW.Call(hwnd, wmNcLButtonDown, htCaption, 0)
}

func minimize(hwnd uintptr) { pShowWindow.Call(hwnd, swMinimize) }

func messageBox(title, text string) {
	t, _ := windows.UTF16PtrFromString(title)
	m, _ := windows.UTF16PtrFromString(text)
	pMessageBoxW.Call(0, uintptr(unsafe.Pointer(m)), uintptr(unsafe.Pointer(t)), 0x10)
}

func uiLang() string {
	id, _, _ := pGetUserDefaultUILang.Call()
	// Ті самі мови, що й у LinkUp; решта — англійська.
	switch id & 0x3ff {
	case 0x22, 0x19, 0x23: // українська; російська й білоруська — теж українська, як у LinkUp
		return "uk"
	case 0x07:
		return "de"
	case 0x0a:
		return "es"
	case 0x0c:
		return "fr"
	case 0x10:
		return "it"
	case 0x16:
		return "pt"
	}
	return "en"
}

type browseInfo struct {
	Owner        uintptr
	Root         uintptr
	DisplayName  *uint16
	Title        *uint16
	Flags        uint32
	Callback     uintptr
	LParam       uintptr
	Image        int32
}

// pickFolder — стандартний діалог вибору папки. Порожній рядок — скасовано.
func pickFolder(hwnd uintptr, title string) string {
	buf := make([]uint16, windows.MAX_PATH)
	t, _ := windows.UTF16PtrFromString(title)
	bi := browseInfo{Owner: hwnd, DisplayName: &buf[0], Title: t, Flags: 0x0001 | 0x0040} // RETURNONLYFSDIRS | NEWDIALOGSTYLE
	pidl, _, _ := pSHBrowseForFolderW.Call(uintptr(unsafe.Pointer(&bi)))
	if pidl == 0 {
		return ""
	}
	defer pCoTaskMemFree.Call(pidl)
	path := make([]uint16, 1024)
	if r, _, _ := pSHGetPathFromIDListW.Call(pidl, uintptr(unsafe.Pointer(&path[0]))); r == 0 {
		return ""
	}
	return windows.UTF16ToString(path)
}

func knownFolder(id *windows.KNOWNFOLDERID, fallback string) string {
	if p, err := windows.KnownFolderPath(id, 0); err == nil && p != "" {
		return p
	}
	return fallback
}

func desktopDir() string {
	home, _ := os.UserHomeDir()
	return knownFolder(windows.FOLDERID_Desktop, filepath.Join(home, "Desktop"))
}

func startMenuDir() string {
	return knownFolder(windows.FOLDERID_Programs, filepath.Join(os.Getenv("APPDATA"), `Microsoft\Windows\Start Menu\Programs`))
}

func hidden(cmd *exec.Cmd) *exec.Cmd {
	cmd.SysProcAttr = &syscall.SysProcAttr{HideWindow: true, CreationFlags: 0x08000000} // CREATE_NO_WINDOW
	return cmd
}

// powershell виконує короткий скрипт без вікна. Значення передаються через змінні середовища,
// щоб шляхи з пробілами й апострофами не ламали команду.
func powershell(script string, env ...string) error {
	cmd := hidden(exec.Command("powershell.exe", "-NoProfile", "-NonInteractive", "-ExecutionPolicy", "Bypass", "-Command", script))
	cmd.Env = append(os.Environ(), env...)
	return cmd.Run()
}

func createShortcut(lnk, target, args, workdir, icon string) error {
	return powershell(
		`$s=(New-Object -ComObject WScript.Shell).CreateShortcut($env:LU_LNK);`+
			`$s.TargetPath=$env:LU_TARGET;$s.Arguments=$env:LU_ARGS;$s.WorkingDirectory=$env:LU_DIR;`+
			`$s.IconLocation=$env:LU_ICON;$s.Description='LinkUp';$s.Save()`,
		"LU_LNK="+lnk, "LU_TARGET="+target, "LU_ARGS="+args, "LU_DIR="+workdir, "LU_ICON="+icon+",0")
}

// closeRunning закриває LinkUp, запущений саме з цієї папки. Інші програми не чіпає.
func closeRunning(dir string) {
	_ = powershell(
		`Get-Process -ErrorAction SilentlyContinue | Where-Object { $_.Path -and $_.Path.StartsWith($env:LU_DIR + '\', 'OrdinalIgnoreCase') } | Stop-Process -Force -ErrorAction SilentlyContinue`,
		"LU_DIR="+strings.TrimRight(dir, `\`))
}

const uninstKey = `Software\Microsoft\Windows\CurrentVersion\Uninstall\LinkUp`

type existing struct {
	Dir     string
	Version string
}

func findExisting() *existing {
	k, err := registry.OpenKey(registry.CURRENT_USER, uninstKey, registry.QUERY_VALUE)
	if err != nil {
		return nil
	}
	defer k.Close()
	dir, _, _ := k.GetStringValue("InstallLocation")
	ver, _, _ := k.GetStringValue("DisplayVersion")
	if dir == "" {
		return nil
	}
	if _, err := os.Stat(filepath.Join(dir, "app", "LinkUp.jar")); err != nil {
		return nil
	}
	return &existing{Dir: dir, Version: ver}
}

func writeUninstallEntry(dir, version string, sizeKB uint32) error {
	k, _, err := registry.CreateKey(registry.CURRENT_USER, uninstKey, registry.ALL_ACCESS)
	if err != nil {
		return err
	}
	defer k.Close()
	un := filepath.Join(dir, "Uninstall.exe")
	_ = k.SetStringValue("DisplayName", "LinkUp")
	_ = k.SetStringValue("DisplayVersion", version)
	_ = k.SetStringValue("Publisher", "LinkUp")
	_ = k.SetStringValue("DisplayIcon", filepath.Join(dir, "LinkUp.ico"))
	_ = k.SetStringValue("InstallLocation", dir)
	_ = k.SetStringValue("UninstallString", `"`+un+`" --uninstall`)
	_ = k.SetStringValue("QuietUninstallString", `"`+un+`" --uninstall --quiet`)
	_ = k.SetDWordValue("NoModify", 1)
	_ = k.SetDWordValue("NoRepair", 1)
	_ = k.SetDWordValue("EstimatedSize", sizeKB)
	return nil
}

func deleteUninstallEntry() {
	_ = registry.DeleteKey(registry.CURRENT_USER, uninstKey)
}

// deleteJavaPrefs прибирає налаштування LinkUp, які Java зберігає в реєстрі (java.util.prefs).
func deleteJavaPrefs() {
	k, err := registry.OpenKey(registry.CURRENT_USER, `Software\JavaSoft\Prefs\edu`, registry.ALL_ACCESS)
	if err != nil {
		return
	}
	defer k.Close()
	name, _ := windows.UTF16PtrFromString("linkup")
	pRegDeleteTreeW.Call(uintptr(k), uintptr(unsafe.Pointer(name)))
}

// scheduleSelfDelete видаляє Uninstall.exe і порожню папку після виходу з програми.
func scheduleSelfDelete(exe, dir string) {
	script := `ping -n 3 127.0.0.1 >nul & del /f /q "` + exe + `" & rmdir "` + dir + `"`
	cmd := exec.Command("cmd.exe")
	// Готовий рядок команди: стандартне екранування Go зламало б лапки для cmd.
	cmd.SysProcAttr = &syscall.SysProcAttr{HideWindow: true, CreationFlags: 0x08000000, CmdLine: `cmd.exe /c "` + script + `"`}
	_ = cmd.Start()
}
