#!/bin/bash
# cost.sh build|run: measures three versions of the library on one device, in turns
set -e
V="old main new off"
if [ $1 = build ]; then
  for v in $V; do
    c=$(eval echo \$$v)
    git fetch -q --depth 1 https://github.com/skydoves/Cloudy $c
    rm -rf cloudy/src/{common,android,skiko,ios,macos,desktop,wasmJs}Main
    git checkout FETCH_HEAD -- cloudy/src
    git checkout $GITHUB_SHA -- cloudy/src/androidDeviceTest
    find cloudy/src/androidDeviceTest -type f ! -name FollowCostProbe.kt ! -name AndroidManifest.xml -delete
    [ $v = off ] && sed -i 's/rememberSky()/rememberSky(followsContent = false)/' cloudy/src/androidDeviceTest/kotlin/com/skydoves/cloudy/FollowCostProbe.kt
    ./gradlew -q :cloudy:assembleAndroidDeviceTest
    cp cloudy/build/outputs/apk/androidTest/cloudy-androidTest.apk $v.apk
  done
else
  adb shell settings put global hide_error_dialogs 1
  adb logcat -G 4M; adb logcat -c
  : > cost.txt
  for round in 1 2 3; do
    for v in old main new off off new main old; do
      apk=$v; [ $v = noskip ] && apk=new
      adb install -r -t -g $apk.apk > /dev/null
      adb logcat -c
      timeout 175 adb shell am instrument -w -e version $v -e class com.skydoves.cloudy.FollowCostProbe -e androidx.benchmark.suppressErrors EMULATOR,UNLOCKED,LOW-BATTERY,ENG-BUILD com.skydoves.cloudy.test/androidx.benchmark.junit4.AndroidBenchmarkRunner | grep -E "^OK|FAIL|Error" || true
      adb logcat -d -s PROBE | grep -o "COST .*" | tee -a cost.txt || true
    done
  done
fi
