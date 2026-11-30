# Інсталятор LinkUp

`LinkUp-Setup-<версія>.exe` = `setup` (вікно інсталятора, Go + WebView2) + архів tar.zst з Java і програмою.

Що ставиться (у `%LOCALAPPDATA%\Programs\LinkUp`, без прав адміністратора):

- `runtime\` — власна Java 23 (з `.jdks\openjdk-23.0.2` без jmods, include, src.zip). `runtime\bin\LinkUp.exe` — це копія `javaw.exe`.
- `app\LinkUp.jar` — програма. Вбудоване оновлення в LinkUp замінює саме цей файл.
- `LinkUp.ico`, `Uninstall.exe`, ярлики в «Пуск» і (за вибором) на робочому столі, запис у «Параметри → Програми».

PATH, JAVA_HOME і реєстр Java не змінюються. `.env` в інсталятор не потрапляє.

## Збірка

Потрібен Go 1.22+.

1. Зберіть папку `root`:
   ```
   root\runtime\...        вміст openjdk-23.0.2 без jmods, include, lib\src.zip, lib\ct.sym
   root\runtime\bin\LinkUp.exe   копія runtime\bin\javaw.exe
   root\app\LinkUp.jar
   root\LinkUp.ico
   ```
2. Вікно інсталятора:
   ```
   cd installer\setup
   go mod tidy
   go build -trimpath -ldflags "-s -w -H windowsgui" -o setup-stub.exe .
   ```
   `rsrc_windows_amd64.syso` (іконка + маніфест) уже лежить поруч, Go підхопить його сам.
3. Пакування:
   ```
   cd ..\packer
   go mod tidy
   go run . -stub ..\setup\setup-stub.exe -root <шлях до root> -version 1.0.2 -out LinkUp-Setup-1.0.2.exe
   ```

`Uninstall.exe --uninstall` — видалення з вікном, `--uninstall --quiet` — без вікна.
