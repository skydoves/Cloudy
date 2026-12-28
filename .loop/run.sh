#!/bin/sh
# Every scene in a process of its own, five rounds. A failure is a result here, not an error.
adb install -r -t cloudy/build/outputs/apk/androidTest/cloudy-androidTest.apk
adb shell settings put global hide_error_dialogs 1
C=com.skydoves.cloudy.ReportedStateLoopTest
T=$(grep -A1 '@Test' .loop/Test.kt | sed -n 's/.*fun \([A-Za-z_]*\)().*/\1/p')
T=$(echo $T | tr ' ' '\n' | grep -E 'LayerInContent|layerInContent|derived|^statusOfBlurred|^resultOfBlurred|noLayer_statusOf|noSky_status')
for r in 1 2 3; do for t in $T; do
  adb shell log -t StateLoop "refreshes/reports: none of $t"
  out=$(timeout 120 adb shell am instrument -w -e androidx.benchmark.suppressErrors EMULATOR,UNLOCKED,LOW-BATTERY,DEBUGGABLE -e class $C#$t com.skydoves.cloudy.test/androidx.benchmark.junit4.AndroidBenchmarkRunner 2>&1 | grep -E 'Error:|Exception|^OK|crash' | head -1 | cut -c1-200)
  counts=$(adb logcat -d -s StateLoop:I | grep -o "refreshes/reports.*" | tail -1)
  ran=$(adb logcat -d -s StateLoop:I | awk '/none of/{a=0;b=0} /comparing=true/{a++} /comparing=false/{b++} END{print "content ran for the comparison " a+0 ", for the screen or a capture " b+0}')
  echo "RESULT $1 $t $r ${out:-timeout} $counts $ran" | tee -a results.txt
done; done
