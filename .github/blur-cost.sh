#!/bin/bash
# blur-cost.sh build|cost|content: measures what cloudy(radius) costs, for versions and variants in turns
P=com.skydoves.cloudy.test
S="-e androidx.benchmark.suppressErrors EMULATOR,UNLOCKED,LOW-BATTERY,ENG-BUILD"
R=$P/androidx.benchmark.junit4.AndroidBenchmarkRunner
case $1 in
build)
  set -e
  ./gradlew -q :cloudy:packageAndroidDeviceTest
  cp cloudy/build/outputs/apk/androidTest/cloudy-androidTest.apk new.apk
  [ "$2" = cost ] || exit 0
  cp -R cloudy/src/androidDeviceTest /tmp/probe
  for v in old; do
    c=$(eval echo \$$v)
    git fetch -q --depth 1 https://github.com/skydoves/Cloudy $c
    rm -rf cloudy/src/{common,android,skiko,ios,macos,desktop,wasmJs}Main
    git checkout FETCH_HEAD -- cloudy/src
    rm -rf cloudy/src/androidDeviceTest; cp -R /tmp/probe cloudy/src/androidDeviceTest
    find cloudy/src/androidDeviceTest -type f ! -name BlurCostProbe.kt ! -name AndroidManifest.xml -delete
    ./gradlew -q :cloudy:packageAndroidDeviceTest
    cp cloudy/build/outputs/apk/androidTest/cloudy-androidTest.apk $v.apk
  done
  ;;
cost)
  adb shell settings put global hide_error_dialogs 1
  adb logcat -G 4M
  : > result.txt
  LIST="old new new:all new:all+pause500 new:all+pause500+gap500"
  BACK=$(echo $LIST | tr ' ' '\n' | tac)
  last=
  for v in $LIST $BACK $LIST $BACK; do
    apk=${v%%:*}; variant=${v#*:}; [ "$variant" = "$v" ] && variant=
    [ "$apk" = "$last" ] || { adb install -r -t -g $apk.apk > /dev/null; last=$apk; }
    adb logcat -c
    timeout 200 adb shell am instrument -w -e version $apk -e variant "'$variant'" -e class com.skydoves.cloudy.BlurCostProbe#cost $S $R | grep -E "^OK|FAIL|Error|shortMsg" || true
    adb logcat -d -s PROBE | grep -o "BLUR .*" | tee -a result.txt || true
    adb logcat -c
    timeout 100 adb shell am instrument -w -e version $apk -e variant "'$variant'" -e class com.skydoves.cloudy.BlurCostProbe#shownPictures $S $R | grep -E "FAIL|Error|shortMsg" || true
    adb logcat -d -s PROBE | grep -o "SHOWN .*" | tee -a result.txt || true
  done
  ;;
lag)
  adb shell settings put global hide_error_dialogs 1
  adb install -r -t -g new.apk > /dev/null
  : > result.txt
  for variant in all+pause500+gap500 all "" all+pause500+gap500 all; do
    adb logcat -c
    timeout 420 adb shell am instrument -w -e version new -e variant "'$variant'" -e class com.skydoves.cloudy.BlurCostProbe#lag $S $R | grep -E "^OK|FAIL|Error|shortMsg" || true
    adb logcat -d -s PROBE | grep -o "LAG .*" | tee -a result.txt || true
  done
  ;;
content)
  adb shell settings put global hide_error_dialogs 1
  adb install -r -t -g new.apk > /dev/null
  : > result.txt
  bad=0
  for variant in $2; do
    for t in withoutASky inASky inASkyThatShowsTheKindOfState; do
      adb logcat -c
      out=$(timeout 720 adb shell am instrument -w -e variant "$variant" -e class com.skydoves.cloudy.BlurredContentTest#$t $S $R | grep -E "^OK|FAIL|AssertionError|shortMsg" | head -3)
      echo "TEST $variant $t: $out" | tee -a result.txt
      echo "$out" | grep -q "^OK" || bad=1
      adb logcat -d -s PROBE | grep -o "CONTENT .*" | sed "s/^/$variant /" | tee -a result.txt || true
    done
  done
  exit $bad
  ;;
esac
