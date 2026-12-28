# Temporary: runs the tests as CI does and records what is on the screen around them.
mkdir -p center
look() {
  adb exec-out screencap -p > center/$1.png
  adb shell dumpsys window windows > center/$1-windows.txt
  adb logcat -d -b events | grep -E "am_anr|am_crash|am_proc_died" > center/$1-events.txt
  adb logcat -d | grep -E "ANR in|Reason:|isn't responding" > center/$1-anr.txt
  adb shell uptime >> center/$1-events.txt
}
look booted
S="-Pandroid.testInstrumentationRunnerArguments.androidx.benchmark.suppressErrors=EMULATOR,UNLOCKED,LOW-BATTERY,ENG-BUILD"
if [ "$1" = all ]; then
  ./gradlew :cloudy-shaders:connectedAndroidDeviceTest
  look before
  ./gradlew :cloudy:connectedAndroidDeviceTest -Pandroid.testInstrumentationRunnerArguments.tests_regex=Test# $S
  r=$?
else
  ./gradlew :cloudy:packageAndroidDeviceTest :cloudy-shaders:connectedAndroidDeviceTest
  look before
  r=0
  for n in 1 2 3; do
    ./gradlew :cloudy:connectedAndroidDeviceTest "-Pandroid.testInstrumentationRunnerArguments.tests_regex=PopupBackdropTest#(dialog|dialogOverAnAnimation)$" $S || r=1
    look after$n
  done
fi
look end
exit $r
