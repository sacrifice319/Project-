#!/bin/bash
# Android SDK'yı bulut oturumu başında kurar (yalnızca Claude Code web/bulut oturumlarında).
set -euo pipefail

if [ "${CLAUDE_CODE_REMOTE:-}" != "true" ]; then
  exit 0
fi

ANDROID_HOME=/opt/android-sdk
SDKM="$ANDROID_HOME/cmdline-tools/latest/bin/sdkmanager"
PACKAGES=("platform-tools" "platforms;android-35" "build-tools;35.0.0")

# Komut satırı araçları eksikse indir
if [ ! -x "$SDKM" ]; then
  tmp="$(mktemp -d)"
  curl -fsSL -o "$tmp/cmdtools.zip" https://dl.google.com/android/repository/commandlinetools-linux-13114758_latest.zip
  mkdir -p "$ANDROID_HOME/cmdline-tools"
  unzip -q -o "$tmp/cmdtools.zip" -d "$tmp"
  rm -rf "$ANDROID_HOME/cmdline-tools/latest"
  mv "$tmp/cmdline-tools" "$ANDROID_HOME/cmdline-tools/latest"
  rm -rf "$tmp"
fi

# Paketler zaten kuruluysa atla
if [ ! -x "$ANDROID_HOME/platform-tools/adb" ] \
   || [ ! -d "$ANDROID_HOME/platforms/android-35" ] \
   || [ ! -d "$ANDROID_HOME/build-tools/35.0.0" ]; then
  yes | "$SDKM" --sdk_root="$ANDROID_HOME" --licenses > /dev/null 2>&1 || true
  "$SDKM" --sdk_root="$ANDROID_HOME" "${PACKAGES[@]}" > /dev/null 2>&1
fi

# Oturum boyunca ortam değişkenleri
if [ -n "${CLAUDE_ENV_FILE:-}" ]; then
  {
    echo "export ANDROID_HOME=$ANDROID_HOME"
    echo "export ANDROID_SDK_ROOT=$ANDROID_HOME"
    echo "export PATH=\"\$PATH:$ANDROID_HOME/cmdline-tools/latest/bin:$ANDROID_HOME/platform-tools\""
  } >> "$CLAUDE_ENV_FILE"
fi
