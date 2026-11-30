; LinkUp — інсталятор для Windows (NSIS 3, Unicode)
; Встановлює LinkUp разом із власною Java у папку користувача.
; Java лежить лише в $INSTDIR\runtime: PATH, JAVA_HOME і реєстр Java не змінюються,
; тож інші програми й інші версії Java на комп'ютері це не зачіпає.
;
; Збірка: makensis -DVERSION=1.0.1 -DSRC=<папка з runtime\, app\LinkUp.jar, LinkUp.ico> LinkUp.nsi

Unicode true
SetCompressor /SOLID lzma
SetCompressorDictSize 64

!ifndef VERSION
  !define VERSION "1.0.1"
!endif
!ifndef SRC
  !define SRC "build"
!endif

!define APP      "LinkUp"
!define EXE      "runtime\bin\LinkUp.exe"
!define JOPTS    '-Xms128m -Xmx512m --enable-native-access=ALL-UNNAMED -jar "$INSTDIR\app\LinkUp.jar"'
!define UNINST   "Software\Microsoft\Windows\CurrentVersion\Uninstall\${APP}"

Name "${APP}"
OutFile "LinkUp-Setup-${VERSION}.exe"
InstallDir "$LOCALAPPDATA\Programs\${APP}"
InstallDirRegKey HKCU "${UNINST}" "InstallLocation"
RequestExecutionLevel user
BrandingText "${APP} ${VERSION}"

VIProductVersion "${VERSION}.0"
VIAddVersionKey /LANG=0 "ProductName" "${APP}"
VIAddVersionKey /LANG=0 "FileDescription" "${APP} Setup"
VIAddVersionKey /LANG=0 "FileVersion" "${VERSION}"
VIAddVersionKey /LANG=0 "ProductVersion" "${VERSION}"
VIAddVersionKey /LANG=0 "LegalCopyright" "LinkUp"

!include "MUI2.nsh"

!define MUI_ICON   "${SRC}\LinkUp.ico"
!define MUI_UNICON "${SRC}\LinkUp.ico"
!define MUI_ABORTWARNING

!define MUI_FINISHPAGE_RUN
!define MUI_FINISHPAGE_RUN_FUNCTION LaunchApp

!insertmacro MUI_PAGE_WELCOME
!insertmacro MUI_PAGE_DIRECTORY
!insertmacro MUI_PAGE_INSTFILES
!insertmacro MUI_PAGE_FINISH

!insertmacro MUI_UNPAGE_CONFIRM
!insertmacro MUI_UNPAGE_INSTFILES

; Мова майстра — за мовою Windows (українська або англійська)
!insertmacro MUI_LANGUAGE "Ukrainian"
!insertmacro MUI_LANGUAGE "English"


; Закрити LinkUp, запущений саме з цієї папки (інші програми не чіпаємо)
!macro CloseApp
  nsExec::Exec `powershell -NoProfile -NonInteractive -Command "Get-Process LinkUp -ErrorAction SilentlyContinue | Where-Object { $$_.Path -like '$INSTDIR\*' } | Stop-Process -Force"`
  Pop $0
  Sleep 800
!macroend

Section "LinkUp" SecMain
  SectionIn RO
  SetShellVarContext current
  !insertmacro CloseApp

  ; Стару Java прибираємо повністю, щоб після оновлення не лишалось зайвих файлів
  RMDir /r "$INSTDIR\runtime"

  SetOutPath "$INSTDIR"
  File "${SRC}\LinkUp.ico"
  SetOutPath "$INSTDIR\runtime"
  File /r "${SRC}\runtime\*.*"
  SetOutPath "$INSTDIR\app"
  File "${SRC}\app\LinkUp.jar"
  Delete "$INSTDIR\app\LinkUp.jar.bak"

  SetOutPath "$INSTDIR\app"
  CreateShortCut "$SMPROGRAMS\${APP}.lnk" "$INSTDIR\${EXE}" '${JOPTS}' "$INSTDIR\LinkUp.ico" 0
  CreateShortCut "$DESKTOP\${APP}.lnk"    "$INSTDIR\${EXE}" '${JOPTS}' "$INSTDIR\LinkUp.ico" 0

  WriteUninstaller "$INSTDIR\Uninstall.exe"
  WriteRegStr   HKCU "${UNINST}" "DisplayName"     "${APP}"
  WriteRegStr   HKCU "${UNINST}" "DisplayVersion"  "${VERSION}"
  WriteRegStr   HKCU "${UNINST}" "Publisher"       "LinkUp"
  WriteRegStr   HKCU "${UNINST}" "DisplayIcon"     "$INSTDIR\LinkUp.ico"
  WriteRegStr   HKCU "${UNINST}" "InstallLocation" "$INSTDIR"
  WriteRegStr   HKCU "${UNINST}" "UninstallString" '"$INSTDIR\Uninstall.exe"'
  WriteRegStr   HKCU "${UNINST}" "QuietUninstallString" '"$INSTDIR\Uninstall.exe" /S'
  WriteRegDWORD HKCU "${UNINST}" "NoModify" 1
  WriteRegDWORD HKCU "${UNINST}" "NoRepair" 1
  WriteRegDWORD HKCU "${UNINST}" "EstimatedSize" 260000
SectionEnd

Function LaunchApp
  SetOutPath "$INSTDIR\app"
  Exec `"$INSTDIR\${EXE}" ${JOPTS}`
FunctionEnd

Section "Uninstall"
  SetShellVarContext current
  !insertmacro CloseApp
  Delete "$SMPROGRAMS\${APP}.lnk"
  Delete "$DESKTOP\${APP}.lnk"
  RMDir /r "$INSTDIR\runtime"
  RMDir /r "$INSTDIR\app"
  Delete "$INSTDIR\LinkUp.ico"
  Delete "$INSTDIR\Uninstall.exe"
  RMDir "$INSTDIR"
  DeleteRegKey HKCU "${UNINST}"
  ; Дані користувача (%USERPROFILE%\.linkup — вхід, кеш, налаштування) не видаляємо
SectionEnd
