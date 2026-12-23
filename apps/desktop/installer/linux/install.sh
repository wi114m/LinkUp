#!/usr/bin/env bash
# Ставить LinkUp для поточного користувача, без прав адміністратора.
#   ./install.sh            встановити або оновити
#   ./install.sh --remove   видалити програму (чати й налаштування в ~/.linkup лишаються)
set -euo pipefail
data=${XDG_DATA_HOME:-$HOME/.local/share}
dir=$data/linkup-app
menu=$data/applications/linkup.desktop
bin=$HOME/.local/bin/linkup

if [ "${1:-}" = --remove ]; then
  rm -rf "$dir"
  rm -f "$menu" "$bin"
  echo "LinkUp removed. Your data is still in ~/.linkup"
  exit 0
fi

src=$(cd "$(dirname "$0")" && pwd)
[ -x "$src/bin/LinkUp" ] || { echo "bin/LinkUp not found next to install.sh" >&2; exit 1; }
if [ "$src" != "$dir" ]; then
  rm -rf "$dir.new"
  mkdir -p "$data/applications" "$HOME/.local/bin"
  cp -a "$src" "$dir.new"
  rm -rf "$dir"
  mv "$dir.new" "$dir"
fi
ln -sf "$dir/bin/LinkUp" "$bin"
cat > "$menu" <<EOF
[Desktop Entry]
Type=Application
Name=LinkUp
Comment=LinkUp messenger
Exec="$dir/bin/LinkUp"
Icon=$dir/lib/LinkUp.png
Terminal=false
Categories=Network;InstantMessaging;
StartupWMClass=edu.linkup.App
EOF
echo "LinkUp is installed. Open it from the app menu or run: $bin"
