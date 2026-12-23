#!/usr/bin/env bash
# Збирає LinkUp для Linux x64: linkup_<версія>_amd64.deb і LinkUp-<версія>-linux-x64.tar.gz у target/linux.
# Потрібні JDK 23 (з jmods), dpkg-deb, fakeroot, binutils. Збирати на найстарішій Ubuntu, яку підтримуємо:
# залежності пакета беруться із системи, де його зібрано.
set -euo pipefail
here=$(cd "$(dirname "$0")" && pwd)
app=$(cd "$here/../.." && pwd)
out=$app/target/linux
version=$(grep -oP 'CURRENT_VERSION = "\K[^"]+' "$app/src/main/java/edu/linkup/utils/UpdateService.java")

rm -rf "$out" "$app/target/classes"
mkdir -p "$out/in"
cd "$app"
bash ./mvnw -q -B compile dependency:build-classpath -DincludeScope=runtime "-Dmdep.outputFile=$out/cp.txt"
java -Dfile.encoding=UTF-8 installer/FatJar.java target/classes "$out/cp.txt" "$out/in/LinkUp.jar"

image=(--type app-image --name LinkUp --app-version "$version" --vendor LinkUp --dest "$out"
  --input "$out/in" --main-jar LinkUp.jar --main-class edu.linkup.Launcher
  --icon src/main/resources/edu/linkup/images/linkup-logo-256.png
  --java-options "-Xms128m" --java-options "-Xmx512m" --java-options "--enable-native-access=ALL-UNNAMED"
  --add-modules java.se,jdk.unsupported,jdk.crypto.ec,jdk.crypto.cryptoki,jdk.httpserver,jdk.charsets,jdk.localedata,jdk.zipfs,jdk.jsobject,jdk.xml.dom)
jpackage "${image[@]}"

av() { local n=$1 s= v; shift; for v in "$@"; do s+="${s:+ | }$n$v"; done; echo "$s"; }
jpackage --type deb --name LinkUp --app-image "$out/LinkUp" --dest "$out" --app-version "$version" \
  --vendor LinkUp --description "LinkUp messenger" --about-url https://github.com/wi114m/LinkUp \
  --resource-dir "$here/res" --icon src/main/resources/edu/linkup/images/linkup-logo-256.png \
  --linux-package-name linkup --linux-deb-maintainer noreply@github.com --linux-shortcut --linux-menu-group Network \
  --linux-package-deps "libgtk-3-0, libpulse0, pipewire-alsa | libasound2-plugins, libxtst6, libxrandr2, libxcomposite1, libxdamage1, libxfixes3, libgbm1, libdrm2, libsecret-tools, xdg-utils, $(av libavcodec 61 60 59 58), $(av libavformat 61 60 59 58)"

install -m 755 "$here/install.sh" "$out/LinkUp/install.sh"
tar -C "$out" --owner=0 --group=0 -czf "$out/LinkUp-$version-linux-x64.tar.gz" LinkUp
cd "$out"
sha256sum ./*.deb ./*.tar.gz | tee SHA256SUMS
