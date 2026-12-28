#!/usr/bin/env bash
set -euo pipefail
# Ensure instrumentation starts on an awake, unlocked emulator.
adb shell svc power stayon true
adb shell input keyevent KEYCODE_WAKEUP
adb shell wm dismiss-keyguard
# The first-use Android fullscreen tutorial can take focus from Espresso.
adb shell settings put secure immersive_mode_confirmations confirmed
if ! gradle --stacktrace :app:connectedDebugAndroidTest; then
  adb shell dumpsys window | grep -E 'mCurrentFocus|mFocusedApp|mShowingLockscreen|ImmersiveModeConfirmation' || true
  adb logcat -d -s SimpleTagTest || true
  exit 1
fi
id=app.simpletag.game
if [[ "$ST_KIND" == debug ]]; then id+=.dev; fi
adb install -r "delivery/SimpleTag-v$ST_VERSION.apk"
adb shell am start -W -S -n "$id/app.simpletag.game.MainActivity" | tee "$RUNNER_TEMP/launch"
grep -F 'Status: ok' "$RUNNER_TEMP/launch"
sleep 4
adb shell pidof "$id" || { adb logcat -d -t 120; exit 1; }
