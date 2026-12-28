#!/bin/bash
# capture.sh build|run: how often the glass is missing, and what captures cost
set -e
if [ $1 = build ]; then
  python3 .github/probe.py new; cp cloudy/src/commonMain/kotlin/com/skydoves/cloudy/internal/CaptureProbe.kt /tmp/
  find cloudy/src/androidDeviceTest -type f ! -name GlassCountProbe.kt ! -name AndroidManifest.xml -delete
  ./gradlew -q :cloudy:assembleAndroidDeviceTest; cp cloudy/build/outputs/apk/androidTest/cloudy-androidTest.apk new.apk
  git fetch -q --depth 1 https://github.com/skydoves/Cloudy $main
  rm -rf cloudy/src/{common,android,skiko,ios,macos,desktop,wasmJs}Main
  git checkout FETCH_HEAD -- cloudy/src/{common,android,skiko,ios,macos,desktop,wasmJs}Main
  python3 .github/probe.py main
  ./gradlew -q :cloudy:assembleAndroidDeviceTest; cp cloudy/build/outputs/apk/androidTest/cloudy-androidTest.apk main.apk
else
  adb shell settings put global hide_error_dialogs 1
  for round in 1 2 3; do
    for v in main new hiding hiding new main; do
      apk=$v; if [ $v = hiding ]; then apk=new; fi
      adb install -r -t -g $apk.apk > /dev/null
      adb logcat -c
      timeout 200 adb shell am instrument -w -e version $v -e class com.skydoves.cloudy.GlassCountProbe -e androidx.benchmark.suppressErrors EMULATOR,UNLOCKED,LOW-BATTERY,ENG-BUILD com.skydoves.cloudy.test/androidx.benchmark.junit4.AndroidBenchmarkRunner | grep -E "^OK|FAIL|Error" || true
      adb logcat -d -s GLASS | grep -o "SUM .*" || true
    done
  done
fi
