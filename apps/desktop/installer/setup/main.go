//go:build windows

// LinkUp Setup — власний інсталятор LinkUp.
//
// Exe = цей стаб + архів (tar.zst із runtime\, app\LinkUp.jar, LinkUp.ico) + 32-байтний підпис у кінці.
// Архів дописує packer (installer/packer). Java ставиться лише в <папка>\runtime:
// PATH, JAVA_HOME і реєстр Java не змінюються.
//
// Запуск з --uninstall (так його викликає «Параметри → Програми») — режим видалення.
package main

import (
	"archive/tar"
	"bytes"
	_ "embed"
	"encoding/binary"
	"encoding/json"
	"errors"
	"fmt"
	"io"
	"os"
	"os/exec"
	"path/filepath"
	"strings"
	"sync"
	"time"

	webview2 "github.com/jchv/go-webview2"
	"github.com/klauspost/compress/zstd"
)

//go:embed ui/index.html
var indexHTML string

const (
	magic      = "LUPAYLD1"
	footerSize = 32
	javaOpts   = `-Xms128m -Xmx512m --enable-native-access=ALL-UNNAMED -jar`
)

type manifest struct {
	Version string `json:"version"`
	Total   int64  `json:"total"`
	Files   int    `json:"files"`
}

type payload struct {
	exe      string
	stubSize int64
	offset   int64
	size     int64
	man      manifest
}

func readPayload(exe string) (*payload, error) {
	f, err := os.Open(exe)
	if err != nil {
		return nil, err
	}
	defer f.Close()
	st, err := f.Stat()
	if err != nil {
		return nil, err
	}
	if st.Size() < footerSize {
		return nil, errors.New("no payload")
	}
	foot := make([]byte, footerSize)
	if _, err := f.ReadAt(foot, st.Size()-footerSize); err != nil {
		return nil, err
	}
	if string(foot[:8]) != magic {
		return nil, errors.New("no payload")
	}
	p := &payload{exe: exe}
	p.stubSize = int64(binary.LittleEndian.Uint64(foot[8:16]))
	p.size = int64(binary.LittleEndian.Uint64(foot[16:24]))
	p.offset = p.stubSize
	// Маніфест — перший запис архіву.
	tr, closeFn, err := p.open(f)
	if err != nil {
		return nil, err
	}
	defer closeFn()
	h, err := tr.Next()
	if err != nil || h.Name != "payload.json" {
		return nil, errors.New("bad payload")
	}
	if err := json.NewDecoder(tr).Decode(&p.man); err != nil {
		return nil, err
	}
	return p, nil
}

func (p *payload) open(f *os.File) (*tar.Reader, func(), error) {
	sec := io.NewSectionReader(f, p.offset, p.size)
	dec, err := zstd.NewReader(sec, zstd.WithDecoderConcurrency(0), zstd.WithDecoderLowmem(false))
	if err != nil {
		return nil, nil, err
	}
	return tar.NewReader(dec), dec.Close, nil
}

// ───────────────────────── стан і зв'язок з UI ─────────────────────────

type app struct {
	w       webview2.WebView
	hwnd    uintptr
	exe     string
	pay     *payload
	mode    string // install | uninstall
	busy    bool
	mu      sync.Mutex
	lastDir string
	lang    string
}

func (a *app) eval(js string) {
	a.w.Dispatch(func() { a.w.Eval(js) })
}

func (a *app) call(fn string, args ...any) {
	parts := make([]string, len(args))
	for i, v := range args {
		b, _ := json.Marshal(v)
		parts[i] = string(b)
	}
	a.eval("ui." + fn + "(" + strings.Join(parts, ",") + ")")
}

func defaultDir() string {
	return filepath.Join(os.Getenv("LOCALAPPDATA"), "Programs", "LinkUp")
}

type envInfo struct {
	Mode       string `json:"mode"`
	Lang       string `json:"lang"`
	Version    string `json:"version"`
	Dir        string `json:"dir"`
	Existing   string `json:"existing"` // версія, яка вже стоїть ("" — немає)
	SizeMB     int64  `json:"sizeMB"`
	DataDir    string `json:"dataDir"`
	HasData    bool   `json:"hasData"`
}

func (a *app) env() envInfo {
	e := envInfo{Mode: a.mode, Lang: a.lang, Dir: defaultDir()}
	home, _ := os.UserHomeDir()
	e.DataDir = filepath.Join(home, ".linkup")
	if _, err := os.Stat(e.DataDir); err == nil {
		e.HasData = true
	}
	if a.pay != nil {
		e.Version = a.pay.man.Version
		e.SizeMB = a.pay.man.Total / (1 << 20)
	}
	if ex := findExisting(); ex != nil {
		e.Existing = ex.Version
		e.Dir = ex.Dir
		if e.Existing == "" {
			e.Existing = "?"
		}
	}
	if a.mode == "uninstall" {
		e.Dir = filepath.Dir(a.exe)
	}
	return e
}

// ───────────────────────── встановлення ─────────────────────────

func (a *app) install(dir string, desktop bool) {
	a.mu.Lock()
	if a.busy {
		a.mu.Unlock()
		return
	}
	a.busy = true
	a.mu.Unlock()
	go func() {
		err := a.doInstall(filepath.Clean(dir), desktop)
		a.mu.Lock()
		a.busy = false
		a.mu.Unlock()
		if err != nil {
			a.call("failed", err.Error())
			return
		}
		a.lastDir = filepath.Clean(dir)
		a.call("installed", a.lastDir)
	}()
}

func (a *app) stage(key string, p float64) { a.call("progress", p, key) }

func (a *app) doInstall(dir string, desktop bool) error {
	if !filepath.IsAbs(dir) {
		return fmt.Errorf("ERR_DIR")
	}
	a.stage("prepare", 0)
	if err := os.MkdirAll(dir, 0o755); err != nil {
		return fmt.Errorf("ERR_DIR|%v", err)
	}
	closeRunning(dir)
	time.Sleep(400 * time.Millisecond)
	for i := 0; i < 10; i++ {
		if err := os.RemoveAll(filepath.Join(dir, "runtime")); err == nil {
			break
		} else if i == 9 {
			return fmt.Errorf("ERR_BUSY|%v", err)
		}
		time.Sleep(500 * time.Millisecond)
	}
	_ = os.Remove(filepath.Join(dir, "app", "LinkUp.jar.bak"))

	f, err := os.Open(a.exe)
	if err != nil {
		return err
	}
	defer f.Close()
	tr, closeFn, err := a.pay.open(f)
	if err != nil {
		return err
	}
	defer closeFn()

	total := a.pay.man.Total
	var done int64
	lastPush := time.Time{}
	buf := make([]byte, 1<<20)
	for {
		h, err := tr.Next()
		if err == io.EOF {
			break
		}
		if err != nil {
			return fmt.Errorf("ERR_ARCHIVE|%v", err)
		}
		if h.Name == "payload.json" {
			continue
		}
		name := filepath.FromSlash(h.Name)
		if strings.Contains(name, "..") || filepath.IsAbs(name) {
			continue
		}
		target := filepath.Join(dir, name)
		key := "java"
		if strings.HasPrefix(h.Name, "app/") {
			key = "app"
		}
		switch h.Typeflag {
		case tar.TypeDir:
			if err := os.MkdirAll(target, 0o755); err != nil {
				return fmt.Errorf("ERR_WRITE|%v", err)
			}
			continue
		case tar.TypeReg:
		default:
			continue
		}
		if err := os.MkdirAll(filepath.Dir(target), 0o755); err != nil {
			return fmt.Errorf("ERR_WRITE|%v", err)
		}
		out, err := os.Create(target)
		if err != nil {
			return fmt.Errorf("ERR_WRITE|%v", err)
		}
		for {
			n, rerr := tr.Read(buf)
			if n > 0 {
				if _, werr := out.Write(buf[:n]); werr != nil {
					out.Close()
					return fmt.Errorf("ERR_WRITE|%v", werr)
				}
				done += int64(n)
				if time.Since(lastPush) > 40*time.Millisecond {
					lastPush = time.Now()
					a.stage(key, 0.94*float64(done)/float64(total))
				}
			}
			if rerr == io.EOF {
				break
			}
			if rerr != nil {
				out.Close()
				return fmt.Errorf("ERR_ARCHIVE|%v", rerr)
			}
		}
		if err := out.Close(); err != nil {
			return fmt.Errorf("ERR_WRITE|%v", err)
		}
	}

	a.stage("shortcuts", 0.95)
	// Деінсталятор — це сам стаб без архіву.
	if err := copyPrefix(a.exe, filepath.Join(dir, "Uninstall.exe"), a.pay.stubSize); err != nil {
		return fmt.Errorf("ERR_WRITE|%v", err)
	}
	_ = writeUninstallEntry(dir, a.pay.man.Version, uint32(total/1024))

	launcher := filepath.Join(dir, "runtime", "bin", "LinkUp.exe")
	args := javaOpts + ` "` + filepath.Join(dir, "app", "LinkUp.jar") + `"`
	icon := filepath.Join(dir, "LinkUp.ico")
	work := filepath.Join(dir, "app")
	_ = createShortcut(filepath.Join(startMenuDir(), "LinkUp.lnk"), launcher, args, work, icon)
	deskLnk := filepath.Join(desktopDir(), "LinkUp.lnk")
	if desktop {
		_ = createShortcut(deskLnk, launcher, args, work, icon)
	} else {
		_ = os.Remove(deskLnk)
	}
	a.stage("done", 1)
	return nil
}

func copyPrefix(src, dst string, n int64) error {
	in, err := os.Open(src)
	if err != nil {
		return err
	}
	defer in.Close()
	tmp := dst + ".new"
	out, err := os.Create(tmp)
	if err != nil {
		return err
	}
	if _, err := io.CopyN(out, in, n); err != nil {
		out.Close()
		return err
	}
	if err := out.Close(); err != nil {
		return err
	}
	_ = os.Remove(dst)
	return os.Rename(tmp, dst)
}

func (a *app) launch() {
	dir := a.lastDir
	if dir == "" {
		if ex := findExisting(); ex != nil {
			dir = ex.Dir
		}
	}
	if dir == "" {
		return
	}
	cmd := exec.Command(filepath.Join(dir, "runtime", "bin", "LinkUp.exe"),
		"-Xms128m", "-Xmx512m", "--enable-native-access=ALL-UNNAMED", "-jar", filepath.Join(dir, "app", "LinkUp.jar"))
	cmd.Dir = filepath.Join(dir, "app")
	_ = cmd.Start()
}

// ───────────────────────── видалення ─────────────────────────

func (a *app) uninstall(removeData bool) {
	a.mu.Lock()
	if a.busy {
		a.mu.Unlock()
		return
	}
	a.busy = true
	a.mu.Unlock()
	go func() {
		dir := filepath.Dir(a.exe)
		a.doUninstall(dir, removeData)
		a.mu.Lock()
		a.busy = false
		a.mu.Unlock()
		a.call("uninstalled")
	}()
}

func (a *app) doUninstall(dir string, removeData bool) {
	a.stage("close", 0.05)
	closeRunning(dir)
	time.Sleep(400 * time.Millisecond)
	a.stage("rm_links", 0.15)
	_ = os.Remove(filepath.Join(startMenuDir(), "LinkUp.lnk"))
	_ = os.Remove(filepath.Join(desktopDir(), "LinkUp.lnk"))
	a.stage("rm_java", 0.3)
	_ = os.RemoveAll(filepath.Join(dir, "runtime"))
	a.stage("rm_app", 0.75)
	_ = os.RemoveAll(filepath.Join(dir, "app"))
	_ = os.Remove(filepath.Join(dir, "LinkUp.ico"))
	deleteUninstallEntry()
	if removeData {
		a.stage("data", 0.9)
		home, _ := os.UserHomeDir()
		_ = os.RemoveAll(filepath.Join(home, ".linkup"))
		deleteJavaPrefs()
	}
	a.stage("done", 1)
}

// ───────────────────────── точка входу ─────────────────────────

func main() {
	exe, _ := os.Executable()
	exe, _ = filepath.EvalSymlinks(exe)
	a := &app{exe: exe, lang: uiLang()}

	uninstall := false
	quiet := false
	for _, s := range os.Args[1:] {
		switch strings.ToLower(s) {
		case "--uninstall", "/uninstall":
			uninstall = true
		case "--quiet", "/s", "/quiet":
			quiet = true
		}
	}
	if !uninstall {
		p, err := readPayload(exe)
		if err != nil {
			// Без архіву цей файл — лише деінсталятор.
			uninstall = true
		} else {
			a.pay = p
		}
	}
	a.mode = "install"
	if uninstall {
		a.mode = "uninstall"
	}

	if uninstall && quiet {
		a.doUninstallQuiet()
		return
	}

	dataPath := filepath.Join(os.TempDir(), "LinkUpSetup.WebView2")
	w := webview2.NewWithOptions(webview2.WebViewOptions{
		DataPath:  dataPath,
		AutoFocus: true,
		WindowOptions: webview2.WindowOptions{
			Title:  "LinkUp",
			Width:  720,
			Height: 460,
			IconId: 2,
			Center: true,
		},
	})
	if w == nil {
		if a.lang == "uk" {
			messageBox("LinkUp", "Для інсталятора потрібен Microsoft Edge WebView2.\nВстановіть його з https://go.microsoft.com/fwlink/p/?LinkId=2124703 і запустіть інсталятор ще раз.")
		} else {
			messageBox("LinkUp", "The installer needs Microsoft Edge WebView2.\nInstall it from https://go.microsoft.com/fwlink/p/?LinkId=2124703 and run the installer again.")
		}
		return
	}
	a.w = w
	a.hwnd = uintptr(w.Window())
	frameless(a.hwnd, 720, 460)

	_ = w.Bind("luEnv", func() envInfo { return a.env() })
	_ = w.Bind("luInstall", func(dir string, desktop bool) { a.install(dir, desktop) })
	_ = w.Bind("luUninstall", func(removeData bool) { a.uninstall(removeData) })
	_ = w.Bind("luLaunch", func() { a.launch(); a.w.Dispatch(func() { a.w.Terminate() }) })
	_ = w.Bind("luClose", func() {
		a.mu.Lock()
		busy := a.busy
		a.mu.Unlock()
		if !busy {
			a.w.Dispatch(func() { a.w.Terminate() })
		}
	})
	_ = w.Bind("luMinimize", func() { a.w.Dispatch(func() { minimize(a.hwnd) }) })
	_ = w.Bind("luDrag", func() { a.w.Dispatch(func() { startDrag(a.hwnd) }) })
	_ = w.Bind("luPickFolder", func(title string) {
		a.w.Dispatch(func() {
			if p := pickFolder(a.hwnd, title); p != "" {
				if !strings.EqualFold(filepath.Base(p), "LinkUp") {
					p = filepath.Join(p, "LinkUp")
				}
				a.w.Eval("ui.folderPicked(" + mustJSON(p) + ")")
			}
		})
	})

	w.SetHtml(indexHTML)
	w.Run()
	w.Destroy()

	if a.mode == "uninstall" {
		if _, err := os.Stat(filepath.Join(filepath.Dir(exe), "app")); os.IsNotExist(err) {
			scheduleSelfDelete(exe, filepath.Dir(exe))
		}
	}
	go os.RemoveAll(dataPath)
	time.Sleep(200 * time.Millisecond)
}

func (a *app) doUninstallQuiet() {
	a.w = nil
	dir := filepath.Dir(a.exe)
	closeRunning(dir)
	_ = os.Remove(filepath.Join(startMenuDir(), "LinkUp.lnk"))
	_ = os.Remove(filepath.Join(desktopDir(), "LinkUp.lnk"))
	_ = os.RemoveAll(filepath.Join(dir, "runtime"))
	_ = os.RemoveAll(filepath.Join(dir, "app"))
	_ = os.Remove(filepath.Join(dir, "LinkUp.ico"))
	deleteUninstallEntry()
	scheduleSelfDelete(a.exe, dir)
}

func mustJSON(v any) string {
	var b bytes.Buffer
	_ = json.NewEncoder(&b).Encode(v)
	return strings.TrimSpace(b.String())
}
