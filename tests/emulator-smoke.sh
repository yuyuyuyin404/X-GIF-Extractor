#!/usr/bin/env bash
set -euo pipefail
mkdir -p test-results
adb install v22/X_GIF_Extractor_v2.2.apk
adb shell am start -W -n com.xgif.extractor/.MainActivity | tee test-results/launch-v22.txt
adb shell dumpsys package com.xgif.extractor > test-results/package-v22.txt
grep -q 'versionCode=22' test-results/package-v22.txt
adb shell input keyevent KEYCODE_HOME
adb install -r v30/X_GIF_Extractor_v3.0.apk | tee test-results/upgrade.txt
adb shell dumpsys package com.xgif.extractor > test-results/package-v30.txt
grep -q 'versionCode=30' test-results/package-v30.txt
adb logcat -c
adb shell am start -W -n com.xgif.extractor/.MainActivity | tee test-results/launch-v30.txt
for i in $(seq 1 12); do
  sleep 2
  adb shell uiautomator dump /sdcard/xgif.xml >/dev/null 2>&1 || continue
  adb pull /sdcard/xgif.xml test-results/window.xml >/dev/null 2>&1 || continue
  if grep -q 'V3.0' test-results/window.xml; then break; fi
done
grep -q 'V3.0' test-results/window.xml
adb shell pidof com.xgif.extractor
adb exec-out screencap -p > test-results/home.png
adb shell am force-stop com.xgif.extractor
adb shell am start -W -n com.xgif.extractor/.MainActivity | tee test-results/restart.txt
sleep 3
adb shell pidof com.xgif.extractor
adb logcat -d -s AndroidRuntime:E > test-results/runtime.txt
if grep -q 'FATAL EXCEPTION' test-results/runtime.txt && grep -q 'Process: com.xgif.extractor' test-results/runtime.txt; then exit 1; fi
echo 'PASS: V2.2 install, V3.0 in-place upgrade, version, V3.0 UI, restart, no recorded application fatal crash.'
