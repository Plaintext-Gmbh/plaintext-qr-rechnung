#!/bin/bash
# Mac-App-Store-Bau (Karte 2751): App Sandbox, javacpp-Natives im Bundle statt zur Laufzeit entpackt
# (entpackte dylibs bekommen in der Sandbox das Quarantäne-Attribut, ihr Laden hängt dann in Gatekeeper).
# Aufruf nach "mvn package -Djavacpp.platform=macosx-arm64" im Repo-Wurzelordner.
# Umgebung: VERSION, BUILD (CFBundleVersion, je Upload neu), optional
#   APP_IDENT  Signatur-Identität der App (fehlt: ad-hoc "-", nur zum Testen)
#   PKG_IDENT  Identität «3rd Party Mac Developer Installer» (fehlt: kein pkg)
#   TEAM       Team-ID (mit Profil: application-identifier in die Entitlements)
#   PROFIL     Pfad zum Provisioning-Profil «Mac App Store»
set -euo pipefail
: "${VERSION:?}" "${BUILD:?}"
ident=${APP_IDENT:--}
hier=$(cd "$(dirname "$0")" && pwd)
id=ch.plaintext.qrrechnung
ein=target/store-ein; aus=target/store
rm -rf "$ein" "$aus"; mkdir -p "$ein" "$aus"
cp target/lib/*.jar target/qr-rechnung.jar "$ein/"
for j in "$ein"/*-macosx-arm64.jar; do
  unzip -q -o -j "$j" '*/macosx-arm64/*.dylib' -d "$ein"
  zip -q -d "$j" '*/macosx-arm64/*'   # samt tesseract-Programm und Headern
done
jpackage --type app-image --name Plaintext-QR-Rechnung --app-version "$VERSION" --vendor "Plaintext GmbH" \
  --mac-package-identifier "$id" --mac-package-name "QR-Rechnung" --mac-app-category finance \
  --icon src/packaging/Plaintext-QR-Rechnung.icns \
  --input "$ein" --main-jar qr-rechnung.jar --main-class ch.plaintext.qrzahlteil.Start \
  --add-modules java.base,java.desktop,java.logging,jdk.unsupported \
  --java-options "--enable-native-access=ALL-UNNAMED" \
  --java-options '-Djava.library.path=$APPDIR' \
  --java-options "-Dorg.bytedeco.javacpp.pathsFirst=true" \
  --java-options "-Dorg.bytedeco.javacpp.cacheLibraries=false" \
  --jlink-options "--strip-debug --no-man-pages --no-header-files --strip-native-commands --compress=zip-9" \
  --dest "$aus"
app="$aus/Plaintext-QR-Rechnung.app"
pl="$app/Contents/Info.plist"
/usr/libexec/PlistBuddy -c "Set :CFBundleVersion $BUILD" "$pl"
/usr/libexec/PlistBuddy -c "Add :ITSAppUsesNonExemptEncryption bool false" -c "Set :LSMinimumSystemVersion 11.0" "$pl"
ent="$aus/app.entitlements"; cp "$hier/app.entitlements" "$ent"
if [ -n "${PROFIL:-}" ]; then
  cp "$PROFIL" "$app/Contents/embedded.provisionprofile"
  /usr/libexec/PlistBuddy -c "Add :com.apple.application-identifier string $TEAM.$id" \
    -c "Add :com.apple.developer.team-identifier string $TEAM" "$ent"
fi
# Von innen nach aussen signieren: jede Mach-O-Datei ausser dem Starter, dann die Runtime, dann die App
find "$app/Contents" -type f ! -path "*/Contents/MacOS/Plaintext-QR-Rechnung" -print0 | while IFS= read -r -d '' f; do
  case $(file -b "$f") in
    Mach-O*executable*) codesign --force -s "$ident" --entitlements "$hier/inherit.entitlements" "$f" ;;
    Mach-O*) codesign --force -s "$ident" "$f" ;;
  esac
done
codesign --force -s "$ident" "$app/Contents/runtime"
codesign --force -s "$ident" --entitlements "$ent" "$app"
codesign --verify --deep --strict "$app"
codesign -d --entitlements - --xml "$app" | plutil -p -
if [ -n "${PKG_IDENT:-}" ]; then
  productbuild --component "$app" /Applications --sign "$PKG_IDENT" "$aus/Plaintext-QR-Rechnung.pkg"
  pkgutil --check-signature "$aus/Plaintext-QR-Rechnung.pkg"
fi
