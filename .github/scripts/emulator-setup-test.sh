#!/usr/bin/env bash
# Copyright (C) 2026 MBanucu
# SPDX-License-Identifier: GPL-3.0-or-later
#
# Hosted x86_64 instrumentation run for the shared setup screens.
#
# reactivecircus/android-emulator-runner splits its `script` input on newlines
# and runs each line in its own `sh -c`, so this lives in a file and is called
# as one command. The workflow downloads and verifies the Termux APK before the
# emulator boots; this script only installs and configures it.
#
# Termux is a container for RUN_COMMAND and the PTY. Nothing here installs a
# product: the instrumentation recipes only print text. The debug Termux build
# is required because it is debuggable, so `run-as` can write
# allow-external-apps before Termux first reads it.

set -euo pipefail

root=$(cd "$(dirname "$0")/../.." && pwd)
log_dir=${INSTRUMENT_LOG_DIR:-${RUNNER_TEMP:-/tmp}/setup-instrumentation}
mkdir -p "$log_dir"
export INSTRUMENT_LOG_DIR=$log_dir

phase() {
    printf '== %s ==\n' "$*"
}

bounded() {
    local seconds=$1
    shift
    timeout "$seconds" "$@"
}

# A system dialog in front of the activity makes every Espresso lookup fail.
# The launcher can show an ANR dialog during the first minutes of a hosted
# boot, so this runs again right before the suite.
clear_system_dialogs() {
    adb shell settings put global hide_error_dialogs 1 >/dev/null 2>&1 || true
    adb shell wm dismiss-keyguard >/dev/null 2>&1 || true
    adb shell am broadcast -a android.intent.action.CLOSE_SYSTEM_DIALOGS \
        >/dev/null 2>&1 || true
    local focused=""
    for _ in $(seq 1 10); do
        focused=$(adb shell dumpsys window | tr -d '\r' \
            | grep -m1 'mCurrentFocus=' || true)
        case "$focused" in
            *"Not Responding:"*|*"Application Error:"*) sleep 1 ;;
            *) break ;;
        esac
    done
    case "$focused" in
        *"Not Responding:"*|*"Application Error:"*)
            echo "::error::a system dialog still holds the focus: $focused" >&2
            exit 1
            ;;
    esac
    echo "focus: ${focused:-none}"
}

test_package=io.github.mbanucu.termux.setup.test
termux_package=com.termux
termux_apk=${RUNNER_TEMP:?}/termux.apk
test_apk=$(find "$root/build/outputs/apk/androidTest" -name '*.apk' -print -quit \
    2>/dev/null || true)
if [ -z "$test_apk" ]; then
    echo "::error::assembleDebugAndroidTest produced no test APK" >&2
    exit 1
fi

phase "device"
adb wait-for-device
serial=$(adb get-serialno | tr -d '\r')
case "$serial" in
    emulator-*) ;;
    *)
        echo "::error::no emulator device: adb get-serialno returned '$serial'" >&2
        exit 1
        ;;
esac
abi=$(adb shell getprop ro.product.cpu.abi | tr -d '\r')
if [ "$abi" != x86_64 ]; then
    echo "::error::expected an x86_64 AVD, got '$abi'" >&2
    exit 1
fi
echo "emulator $serial, abi $abi"

# The emulator boot can leave the keyguard or a system dialog in front.
phase "dismiss the keyguard and system dialogs"
clear_system_dialogs

phase "install Termux"
bounded 300 adb install -r -g "$termux_apk"

# allow-external-apps has to exist before Termux first reads its properties.
adb shell "run-as $termux_package sh -c '
  mkdir -p files/home/.termux
  if ! grep -qx allow-external-apps=true files/home/.termux/termux.properties 2>/dev/null; then
    echo allow-external-apps=true >> files/home/.termux/termux.properties
  fi
'"

phase "launch Termux and wait for the bootstrap"
bounded 120 adb shell am start -W -n "$termux_package/.app.TermuxActivity"
bootstrap=
for _ in $(seq 1 150); do
    if adb shell "run-as $termux_package sh -c 'test -x files/usr/bin/bash'" \
            2>/dev/null; then
        bootstrap=yes
        break
    fi
    sleep 2
done
if [ -z "$bootstrap" ]; then
    echo "::error::Termux bootstrap never produced files/usr/bin/bash" >&2
    exit 1
fi

# The transport uses script(1) and stdbuf(1) when they exist and falls back when
# they do not. Install them so the run covers the intended live-output path.
if ! adb shell "run-as $termux_package sh -c 'test -x files/usr/bin/script'"; then
    phase "install Termux packages: util-linux coreutils"
    bounded 900 adb shell "run-as $termux_package env \
      HOME=/data/data/com.termux/files/home \
      PREFIX=/data/data/com.termux/files/usr \
      PATH=/data/data/com.termux/files/usr/bin:/system/bin \
      DEBIAN_FRONTEND=noninteractive \
      bash -lc 'pkg update -y && pkg install -y \
        -o Dpkg::Options::=--force-confdef \
        -o Dpkg::Options::=--force-confnew \
        util-linux coreutils < /dev/null'"
fi

phase "install the instrumentation APK"
bounded 300 adb install -r -g "$test_apk"

# Termux declares RUN_COMMAND as a dangerous permission. -g usually grants it
# at install time; the explicit grant keeps the run independent of that detail.
adb shell "pm grant $test_package com.termux.permission.RUN_COMMAND" \
    >/dev/null 2>&1 || true

# The Termux bootstrap and package install run on the same CPU as the launcher;
# check again that no ANR dialog came back while they worked.
phase "check no system dialog came back"
clear_system_dialogs

# The capture test writes to the instrumentation target's external files dir.
# The emulator is gone after this script, so pull the files while it is alive.
screenshot_source="/sdcard/Android/data/$test_package/files/ui-captures"
screenshot_dir="$log_dir/ui-captures"
adb shell rm -rf "$screenshot_source" >/dev/null 2>&1 || true

phase "run the instrumentation"
log="$log_dir/instrumentation.txt"
set +e
timeout "${INSTRUMENT_TIMEOUT:-900}" adb shell am instrument -w -r \
    -e class io.github.mbanucu.termux.setup.SetupScreensTest,\
io.github.mbanucu.termux.setup.SetupScreensCaptureTest,\
io.github.mbanucu.termux.setup.SetupThemeInstrumentationTest,\
io.github.mbanucu.termux.setup.SetupContentWidthTest \
    "$test_package/androidx.test.runner.AndroidJUnitRunner" \
    >"$log" 2>&1
status=$?
set -e
cat "$log"

phase "collect screenshots"
rm -rf "$screenshot_dir"
mkdir -p "$screenshot_dir"
if ! adb pull "$screenshot_source/." "$screenshot_dir/" >/dev/null 2>&1; then
    echo "::warning::could not pull $screenshot_source" >&2
fi
ls -l "$screenshot_dir"

if [ "$status" -ne 0 ]; then
    echo "::error::instrumentation exited $status" >&2
    exit "$status"
fi
if ! grep -qE '^OK \([1-9][0-9]* tests?\)' "$log"; then
    echo "::error::instrumentation produced no successful test summary" >&2
    exit 1
fi
for name in overview setup-ready setup-missing-permission setup-info-dialog \
        night-help-dialog setup-large-font help-linked check-result check-result-raw \
        tools help about menu landscape tablet \
        consent consent-large-font uninstall uninstall-large-font \
        uninstall-destructive night-uninstall-destructive night-uninstall-confirm \
        night-overview night-setup night-consent night-result night-uninstall night-help \
        night-about; do
    if [ ! -s "$screenshot_dir/$name.png" ]; then
        echo "::error::capture test produced no $name.png" >&2
        exit 1
    fi
done

phase "collect logs"
adb logcat -d -b all >"$log_dir/logcat.txt" 2>&1 || true
adb shell dumpsys activity activities >"$log_dir/activities.txt" 2>&1 || true

phase "done"
