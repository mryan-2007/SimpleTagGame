#!/usr/bin/env bash
set -euo pipefail
gradle --stacktrace :app:connectedDebugAndroidTest
id=app.simpletag.game
if [[ "$ST_KIND" == debug ]]; then id+=.dev; fi
adb install -r "delivery/SimpleTag-v$ST_VERSION.apk"
adb shell am start -W -S -n "$id/app.simpletag.game.MainActivity" | tee "$RUNNER_TEMP/launch"
grep -F 'Status: ok' "$RUNNER_TEMP/launch"
sleep 4
adb shell pidof "$id" || { adb logcat -d -t 120; exit 1; }
