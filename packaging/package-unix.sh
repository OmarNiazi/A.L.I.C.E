#!/usr/bin/env bash
set -euo pipefail

VERSION="${1:-1.0.0}"
if [[ ! "$VERSION" =~ ^[0-9]+([.][0-9]+){0,2}$ ]]; then
    echo "Version must contain one to three numeric components (for example 1.0.0)." >&2
    exit 2
fi

SCRIPT_DIR="$(CDPATH= cd -- "$(dirname -- "$0")" && pwd)"
ROOT_DIR="$(CDPATH= cd -- "$SCRIPT_DIR/.." && pwd)"
PROJECT_DIR="$ROOT_DIR/src/alice"
DIST_DIR="${ALICE_DIST_DIR:-$ROOT_DIR/dist/desktop}"
APP_IMAGE_DIR="$DIST_DIR/app-image"
ARTIFACT_DIR="$DIST_DIR/artifacts"
INPUT_DIR="$PROJECT_DIR/target/jpackage-input"

case "$(uname -s)" in
    Linux)
        INSTALLER_TYPE="deb"
        OS_NAME="linux"
        PLATFORM_OPTIONS=(
            --linux-package-name alice-desktop
            --linux-app-category Education
            --linux-menu-group Education
            --linux-shortcut
        )
        ;;
    Darwin)
        INSTALLER_TYPE="dmg"
        OS_NAME="macos"
        PLATFORM_OPTIONS=(--mac-package-name ALICE)
        ;;
    *)
        echo "This script supports Linux and macOS only." >&2
        exit 2
        ;;
esac

case "$(uname -m)" in
    x86_64|amd64) ARCH="x64" ;;
    arm64|aarch64) ARCH="arm64" ;;
    *) ARCH="$(uname -m)" ;;
esac

if [[ -n "${JAVA_HOME:-}" && -x "$JAVA_HOME/bin/jpackage" ]]; then
    JPACKAGE="$JAVA_HOME/bin/jpackage"
else
    JPACKAGE="$(command -v jpackage || true)"
fi
if [[ -z "$JPACKAGE" ]]; then
    echo "jpackage was not found. Run with a Java 21 JDK and JAVA_HOME set." >&2
    exit 1
fi

rm -rf "$DIST_DIR"
mkdir -p "$APP_IMAGE_DIR" "$ARTIFACT_DIR"

(
    cd "$PROJECT_DIR"
    sh ./mvnw --batch-mode -DskipTests clean package
    cp target/alice-desktop.jar target/jpackage-input/
)

COMMON_OPTIONS=(
    --name ALICE
    --description "Asset Ledger and Identity Chain for Enterprises"
    --vendor "A.L.I.C.E. Student Project"
    --copyright "Copyright 2026 A.L.I.C.E. Team"
    --app-version "$VERSION"
    --input "$INPUT_DIR"
    --main-jar alice-desktop.jar
    --main-class com.alice.ui.DesktopLauncher
    --add-modules java.se,jdk.crypto.ec,jdk.unsupported
    --java-options -Dfile.encoding=UTF-8
)

"$JPACKAGE" \
    "${COMMON_OPTIONS[@]}" \
    --type app-image \
    --dest "$APP_IMAGE_DIR"

tar -C "$APP_IMAGE_DIR" -czf \
    "$ARTIFACT_DIR/ALICE-$VERSION-$OS_NAME-$ARCH-portable.tar.gz" .

"$JPACKAGE" \
    "${COMMON_OPTIONS[@]}" \
    "${PLATFORM_OPTIONS[@]}" \
    --type "$INSTALLER_TYPE" \
    --dest "$ARTIFACT_DIR"

cp "$SCRIPT_DIR/UNSIGNED-NOTICE.txt" "$ARTIFACT_DIR/"

echo "Created $OS_NAME $ARCH artifacts:"
find "$ARTIFACT_DIR" -maxdepth 1 -type f -print
