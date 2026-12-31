#!/bin/bash
# Runs the instrumented tests on the connected device and collects screenshots, videos and the log in ./evidence
set -u
P=com.jewelreels.app
mkdir -p evidence
adb root >/dev/null 2>&1; sleep 3; adb wait-for-device
adb logcat -G 8M; adb logcat -c
adb install -r -g "$(find apks -name '*debug.apk' ! -name '*androidTest*' | head -1)" || exit 1
adb install -r -g "$(find apks -name '*androidTest*.apk' | head -1)" || exit 1
# Everything below runs offline.
adb shell svc wifi disable; adb shell svc data disable; adb shell cmd connectivity airplane-mode enable; sleep 5
adb shell am instrument -w -r $P.test/androidx.test.runner.AndroidJUnitRunner > evidence/tests.txt 2>&1
adb pull /sdcard/Android/data/$P/files/evidence/. evidence/ || true
adb logcat -d > /tmp/logcat.txt; grep -E "EXPORT_SECONDS|AndroidRuntime|preview|TestRunner|export  |FATAL" /tmp/logcat.txt | tail -400 > evidence/log.txt
grep -vE "INSTRUMENTATION_STATUS: (numtests|current|id|stream=$)" evidence/tests.txt | tail -150
grep EXPORT_SECONDS /tmp/logcat.txt
grep -qE "^OK \(" evidence/tests.txt
