#!/bin/bash
# repeat.sh build|run: how often one test fails with two versions of the library
set -e
T=ForegroundBlurRefreshTest#unchangedContent_isCapturedOnce
if [ $1 = build ]; then
  ./gradlew -q :cloudy:assembleAndroidDeviceTest; cp cloudy/build/outputs/apk/androidTest/cloudy-androidTest.apk new.apk
  git fetch -q --depth 1 https://github.com/skydoves/Cloudy e15511e6451c6dec4c2005bf74011c240539db00
  rm -rf cloudy/src; git checkout FETCH_HEAD -- cloudy/src
  ./gradlew -q :cloudy:assembleAndroidDeviceTest; cp cloudy/build/outputs/apk/androidTest/cloudy-androidTest.apk before.apk
else
  adb shell settings put global hide_error_dialogs 1
  for round in 1 2; do for v in before new; do
    adb install -r -t -g $v.apk > /dev/null; bad=0
    for i in $(seq 1 20); do
      timeout 60 adb shell am instrument -w -e class com.skydoves.cloudy.$T -e androidx.benchmark.suppressErrors EMULATOR,UNLOCKED,LOW-BATTERY,ENG-BUILD com.skydoves.cloudy.test/androidx.benchmark.junit4.AndroidBenchmarkRunner 2>/dev/null | grep -q "^OK" || bad=$((bad+1))
    done
    echo "REPEAT $v failed $bad of 20"
  done; done
fi
