#!/bin/bash
# Builds the iPad app in Release and installs it on this Mac (Apple silicon, "Designed for iPad"), to open it from the
# Dock, Launchpad or Spotlight without Xcode: ./iosApp/install-on-mac.sh
#
# macOS doesn't open an iOS .app as is: like the iPad apps installed from the App Store, it's put in a wrapper,
# <name>.app/Wrapper/<name>.app with a WrappedBundle symlink. The app keeps its bundle id, so its data is kept.
#
# The Release configuration is signed for the App Store, which doesn't run on a Mac out of it: the build is signed
# like the Debug one, with the team's development profile (this Mac must be in it, as when Xcode runs the app on it).
set -euo pipefail

ROOT="$(cd "$(dirname "$0")/.." && pwd)"
APP_NAME="Alakastats"
INSTALL_DIR="$HOME/Applications/$APP_NAME.app"
DERIVED_DATA="$ROOT/iosApp/build/mac"
BUILT_APP="$DERIVED_DATA/Build/Products/Release-iphoneos/$APP_NAME.app"
TEAM_ID="$(sed -n 's/^TEAM_ID=//p' "$ROOT/iosApp/Configuration/Config.xcconfig")"

# a busy Gradle daemon is a build already running (e.g. a continuous one): two builds at once would get in each other's way
if (cd "$ROOT" && ./gradlew --status) | grep -q BUSY; then
    echo "A Gradle build is running: stop it, or wait for it to end, then run this script again" >&2
    exit 1
fi

echo "Building $APP_NAME in Release (the Kotlin framework in release takes a few minutes)..."
xcodebuild build \
    -project "$ROOT/iosApp/iosApp.xcodeproj" \
    -scheme iosApp \
    -configuration Release \
    -destination "generic/platform=iOS" \
    -derivedDataPath "$DERIVED_DATA" \
    -quiet \
    CODE_SIGN_STYLE=Automatic \
    CODE_SIGN_IDENTITY="Apple Development" \
    DEVELOPMENT_TEAM="$TEAM_ID" \
    PROVISIONING_PROFILE_SPECIFIER=""

# a running app would only be brought to the front by open, not replaced by the new build
if pgrep -f "/Wrapper/$APP_NAME.app/" > /dev/null; then
    echo "Quitting the running $APP_NAME..."
    osascript -e "quit app \"$INSTALL_DIR\"" 2> /dev/null || true
    for _ in {1..20}; do
        pgrep -f "/Wrapper/$APP_NAME.app/" > /dev/null || break
        sleep 0.5
    done
    pkill -f "/Wrapper/$APP_NAME.app/" || true
fi

echo "Installing it in $INSTALL_DIR..."
# a copy, not a symlink to the build: macOS then says the executable is missing
rm -rf "$INSTALL_DIR/Wrapper/$APP_NAME.app"
mkdir -p "$INSTALL_DIR/Wrapper"
ditto "$BUILT_APP" "$INSTALL_DIR/Wrapper/$APP_NAME.app"
ln -sfn "Wrapper/$APP_NAME.app" "$INSTALL_DIR/WrappedBundle"

open "$INSTALL_DIR"
echo "$APP_NAME $(/usr/libexec/PlistBuddy -c 'Print CFBundleShortVersionString' "$BUILT_APP/Info.plist") is installed"
