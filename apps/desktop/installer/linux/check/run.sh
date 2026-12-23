#!/usr/bin/env bash
# Ставить зібраний пакет у чистій системі й перевіряє його на віртуальному екрані. Запускати від root у контейнері.
#   run.sh <тека з пакетами> <deb|tar> <тека для знімків>
# Адреса сервера LinkUp закрита через /etc/hosts: перевірка не торкається робочої бази.
set -uo pipefail
pk=$(cd "$1" && pwd) kind=$2; mkdir -p "$3"; shots=$(cd "$3" && pwd)
here=$(cd "$(dirname "$0")" && pwd)
bad=0
pass() { echo "PASS  $*"; }
fail() { echo "FAIL  $*"; bad=1; }
check() { local n=$1; shift; if "$@"; then pass "$n"; else fail "$n"; fi; }

echo "127.0.0.1 xaamrjtilqulkgnyearz.supabase.co" >> /etc/hosts
useradd -m tester
work=$(mktemp -d); cp "$here/Probe.java" "$work"; chmod 777 "$work"; chmod 777 "$shots"
as() { runuser -u tester -- env HOME=/home/tester DISPLAY=:7 PULSE_SERVER=unix:/tmp/pa/native "$@"; }

if [ "$kind" = deb ]; then
  export DEBIAN_FRONTEND=noninteractive
  check "install .deb" apt-get install -y -q "$pk"/linkup_*.deb
  app=/opt/linkup/bin/LinkUp jar=/opt/linkup/lib/app/LinkUp.jar
  entry=$(ls /usr/share/applications/linkup.desktop 2>/dev/null | head -1)
else
  as tar -C /home/tester -xzf "$pk"/LinkUp-*-linux-x64.tar.gz
  check "install.sh" as /home/tester/LinkUp/install.sh
  app=/home/tester/.local/bin/linkup jar=/home/tester/.local/share/linkup-app/lib/app/LinkUp.jar
  entry=/home/tester/.local/share/applications/linkup.desktop
fi
check "menu entry" test -s "${entry:-/none}"
[ -n "${entry:-}" ] && { cat "$entry"; desktop-file-validate "$entry" && pass "menu entry is valid" || fail "menu entry is valid"; }

Xvfb :7 -screen 0 1440x900x24 >/dev/null 2>&1 & xvfb=$!
sleep 2; as openbox >/dev/null 2>&1 & sleep 1

# звук: справжній PulseAudio з віртуальним пристроєм
as mkdir -p /tmp/pa; as env XDG_RUNTIME_DIR=/tmp/pa pulseaudio -n --daemonize=yes --exit-idle-time=-1 \
  -L module-null-sink -L "module-native-protocol-unix socket=/tmp/pa/native" 2>/dev/null
printf 'pcm.!default { type pulse }\nctl.!default { type pulse }\n' > /etc/asound.conf
check "sound server" as pactl info

clip() { local out=$1 len=$2; shift 2; ffmpeg -loglevel error -y -f lavfi -i testsrc=size=320x240:rate=25 -f lavfi -i sine=440 -t "$len" "$@" "$work/$out"; chmod 644 "$work/$out"; }
clip a.mp4 3 -pix_fmt yuv420p -c:v h264 -c:a aac
clip long.mp4 20 -pix_fmt yuv420p -c:v h264 -c:a aac
clip silent.mp4 3 -pix_fmt yuv420p -c:v h264 -an
clip sound.m4a 3 -vn -c:a aac
clip sound.wav 3 -vn
clip nob.mp4 3 -pix_fmt yuv420p -c:v h264 -bf 0 -c:a aac
clip stereo.mp4 3 -pix_fmt yuv420p -c:v h264 -c:a aac -ac 2 -ar 48000
probe() { as timeout 90 "$JAVA_HOME/bin/java" --enable-native-access=ALL-UNNAMED -cp "$jar" "$work/Probe.java" "$@" 2>&1 | grep -vi "warning" | tail -15; [ "${PIPESTATUS[0]}" = 0 ]; }
check "keystore" probe keystore
so=$(mktemp -d); unzip -qo "$jar" 'libwebrtc-java-linux*' -d "$so"; missing=$(ldd "$so"/*.so | grep "not found")
check "call library has everything it needs" test -z "$missing"; echo "$missing"
check "call library" probe calls
for f in a.mp4 long.mp4 silent.mp4 sound.m4a sound.wav nob.mp4 stereo.mp4; do check "media $f" probe media "$work/$f"; done

shot() { as import -window root "$shots/$kind-$1.png"; }
windows() { as xdotool search --onlyvisible --name LinkUp 2>/dev/null; }
wait_window() { for _ in $(seq 40); do [ -n "$(windows)" ] && return 0; sleep 1; done; return 1; }
start() { as "$app" > "$work/$1.log" 2>&1 & }
stop() { pkill -u tester -f 'bin/LinkUp|bin/linkup|linkup-app' ; sleep 2; }

start intro; check "first start shows a window" wait_window; sleep 4; shot intro
sleep 9; shot login; stop
check "seed demo profile" probe seed
start main; check "main window" wait_window; sleep 9; shot main
id=$(windows | tail -1); as xprop -id "$id" WM_CLASS
check "window class matches the menu entry" sh -c "xprop -display :7 -id $id WM_CLASS | grep -q edu.linkup.App"

geo() { as xdotool getwindowgeometry --shell "$id" | tr '\n' ' '; }
before=$(geo); eval "$before"
as xdotool mousemove $((X+WIDTH/2)) $((Y+14)) mousedown 1 mousemove_relative 60 40 mousemove_relative 60 40 mouseup 1; sleep 1
after=$(geo); echo "move: $before-> $after"; check "window can be dragged" test "$before" != "$after"
eval "$after"
as xdotool mousemove $((X+WIDTH-1)) $((Y+HEIGHT-1)) mousedown 1 mousemove_relative 40 30 mousemove_relative 40 30 mouseup 1; sleep 1
sized=$(geo); echo "resize: $after-> $sized"; w=$WIDTH; eval "$sized"; check "window can be resized" test "$w" != "$WIDTH"
shot moved

start second; sleep 6
check "second start does not open another copy" test "$(pgrep -u tester -cf 'edu.linkup.Launcher|bin/LinkUp$')" -le 1
check "data folder is private" test "$(stat -c %a /home/tester/.linkup)" = 700
for l in intro main; do echo "--- $l.log"; grep -vi warning "$work/$l.log" | tail -25; done
check "no crash" sh -c "! grep -qE 'UnsatisfiedLinkError|Exception in Application|SIGSEGV' $work/intro.log $work/main.log"
stop

if [ "$kind" = deb ]; then check "remove .deb" apt-get remove -y -q linkup; check "nothing left" sh -c "test ! -e /opt/linkup -a ! -e /usr/bin/linkup -a ! -e /usr/share/applications/linkup.desktop"
else check "install.sh --remove" as /home/tester/.local/share/linkup-app/install.sh --remove; check "program folder removed" test ! -e /home/tester/.local/share/linkup-app; fi
kill $xvfb
exit $bad
