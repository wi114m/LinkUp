# Інсталятор LinkUp

`LinkUp-Setup-<версія>.exe` = `setup` (вікно інсталятора, Go + WebView2) + архів tar.zst з Java і програмою.

Що ставиться (у `%LOCALAPPDATA%\Programs\LinkUp`, без прав адміністратора):

- `runtime\` — власна Java 23 (з `.jdks\openjdk-23.0.2` без jmods, include, src.zip). `runtime\bin\LinkUp.exe` — це копія `javaw.exe`.
- `app\LinkUp.jar` — програма. Вбудоване оновлення в LinkUp замінює саме цей файл.
- `LinkUp.ico`, `Uninstall.exe`, ярлики в «Пуск» і (за вибором) на робочому столі, запис у «Параметри → Програми».

PATH, JAVA_HOME і реєстр Java не змінюються. `.env` в інсталятор не потрапляє.

## Збірка

1. Підняти `CURRENT_VERSION` в `UpdateService.java`.
2. Зібрати все однією командою (Node 22.15+, JDK 23, `.jdks\openjdk-23.0.2`):
   ```
   .\build.ps1 -Stub <setup-stub.exe або попередній LinkUp-Setup-*.exe>
   ```
   Результат: `target\installer\LinkUp-Setup-<версія>.exe`. `LinkUp.jar` для вбудованого оновлення лежить у `target\installer\root\app`.

`-Stub` — вікно інсталятора. Якщо `setup\` не змінювався, його можна взяти з попереднього інсталятора, Go тоді не потрібен.
Новий стаб (Go 1.22+):
```
cd installer\setup
go mod tidy
go build -trimpath -ldflags "-s -w -H windowsgui" -o setup-stub.exe .
```
`rsrc_windows_amd64.syso` (іконка + маніфест) лежить поруч, Go підхопить його сам. `packer\` робить те саме, що `pack.mjs`, але на Go.

`Uninstall.exe --uninstall` — видалення з вікном, `--uninstall --quiet` — без вікна.

# Пакети для Linux

`linux/build.sh` збирає `linkup_<версія>_amd64.deb` (Ubuntu 22.04+, Debian 12+) і `LinkUp-<версія>-linux-x64.tar.gz` з `install.sh` для решти систем. Власна Java всередині.

Збірка йде на GitHub: Actions → «Desktop for Linux» → Run workflow. Якщо вказати тег випуску (наприклад `desktop-v1.7.0`), пакети після перевірки додадуться до нього. Там само `linux/check/run.sh` ставить пакет в Ubuntu 22.04, 24.04, Debian 13 і Fedora та перевіряє вікно, відео, дзвінкову бібліотеку й видалення. Адресу сервера на час перевірки закрито.

Вбудованого оновлення на Linux немає: програма відкриває сторінку випусків, тож пакети для Linux треба додавати до того самого випуску, що й інсталятор Windows.
