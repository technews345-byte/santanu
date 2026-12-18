#!/usr/bin/env bash
# Runs inside the emulator job: install, launch, run instrumented tests. Fails loudly on anything wrong.
set -euo pipefail
APK=apk/PriceRaahi-debug.apk
TEST_APK=apk/PriceRaahi-debug-androidTest.apk
adb wait-for-device
adb shell getprop ro.build.version.release | sed 's/^/Android /'
adb install -r -g "$APK"
adb install -r "$TEST_APK"
adb shell pm list packages | grep -q "package:com.priceraahi.app$" || { echo "::error::App not installed"; exit 1; }
adb shell am start -W -n com.priceraahi.app/.MainActivity | tee launch.txt
grep -q "Status: ok" launch.txt || { echo "::error::Main activity did not launch"; exit 1; }
sleep 3
adb shell dumpsys activity activities | grep -E "mResumedActivity|topResumedActivity" | tee resumed.txt
grep -q "com.priceraahi.app/.MainActivity" resumed.txt || { echo "::error::Main activity is not in front after launch"; exit 1; }
adb exec-out screencap -p > dashboard.png || true
adb shell am force-stop com.priceraahi.app
adb shell am instrument -w -r com.priceraahi.app.test/androidx.test.runner.AndroidJUnitRunner | tee instrument.txt
if grep -qE "FAILURES!!!|INSTRUMENTATION_FAILED|Process crashed|INSTRUMENTATION_CODE: 0" instrument.txt || ! grep -q "^OK (" instrument.txt; then
  echo "::error::Instrumented tests failed"; adb logcat -d -t 400 > logcat.txt || true; exit 1
fi
adb logcat -d -t 400 > logcat.txt || true
echo "Device checks passed"
