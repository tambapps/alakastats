#!/bin/bash
# Builds the Mac app (Compose Desktop, see compose.desktop in composeApp/build.gradle.kts) and installs it on this Mac,
# Apple silicon only, to open it from the Dock, Launchpad or Spotlight: ./iosApp/install-on-mac.sh
#
# Its data is out of the app, in ~/Library/Application Support/Alakastats: installing it again keeps it.
#
# The app is only signed ad hoc, by the build: macOS may ask again, after an installation, to let it read the Showdown
# and Google sessions in the keychain.
#
# It's another app than the iPad one this script used to install, ~/Applications/Alakastats.app, which is left as is.
set -euo pipefail

ROOT="$(cd "$(dirname "$0")/.." && pwd)"
APP_NAME="Alakastats Desktop"
INSTALL_DIR="$HOME/Applications/$APP_NAME.app"
# the isolated build has its own directories: it can run next to another build, e.g. a continuous one
BUILT_APP="$ROOT/composeApp/build-isolated/compose/binaries/main/app/$APP_NAME.app"

echo "Building $APP_NAME..."
# installed between two versions, the app shows its commit too
COMMIT="$(git -C "$ROOT" rev-parse HEAD)"
(cd "$ROOT" && ./gradlew -PisolatedBuild --project-cache-dir .gradle-isolated --quiet -PappCommit="$COMMIT" :composeApp:createDistributable)

# next to the installed one, which is only replaced once the new one is ready
NEW_APP="$HOME/Applications/.$APP_NAME.new.app"
rm -rf "$NEW_APP"
mkdir -p "$HOME/Applications"
ditto "$BUILT_APP" "$NEW_APP"

# a running app would only be brought to the front by open, not replaced by the new build
is_running() { pgrep -f "$INSTALL_DIR/Contents/MacOS/" > /dev/null; }
if is_running; then
    echo "Quitting the running $APP_NAME..."
    osascript -e "quit app \"$INSTALL_DIR\"" 2> /dev/null || true
    for _ in {1..20}; do
        is_running || break
        sleep 0.5
    done
    pkill -f "$INSTALL_DIR/Contents/MacOS/" || true
fi

echo "Installing it in $INSTALL_DIR..."
rm -rf "$INSTALL_DIR"
mv "$NEW_APP" "$INSTALL_DIR"

open "$INSTALL_DIR"
echo "$APP_NAME $(/usr/libexec/PlistBuddy -c 'Print CFBundleShortVersionString' "$INSTALL_DIR/Contents/Info.plist") is installed"
