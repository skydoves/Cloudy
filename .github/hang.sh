# Temporary: hangs the launcher, so that its dialog is on the screen when the tests start.
mkdir -p hang
look() {
  adb exec-out screencap -p > hang/$1.png
  adb shell dumpsys window windows | grep -E "Window #" > hang/$1-windows.txt
  echo "$1: $(grep -o "Application Not Responding.*" hang/$1-windows.txt | sort -u)"
  adb shell settings get global hide_error_dialogs
}
S="-Pandroid.testInstrumentationRunnerArguments.androidx.benchmark.suppressErrors=EMULATOR,UNLOCKED,LOW-BATTERY,ENG-BUILD"
r=0
if [ "$1" = all ]; then
  ./gradlew :cloudy-shaders:connectedAndroidDeviceTest || r=1
  ./gradlew :cloudy:connectedAndroidDeviceTest -Pandroid.testInstrumentationRunnerArguments.tests_regex=Test# $S || r=1
  look end
  exit $r
fi
hang() {
  adb root > /dev/null; adb wait-for-device; sleep 3
  adb shell input keyevent HOME; sleep 3
  home=$(adb shell cmd package resolve-activity --brief -c android.intent.category.HOME -a android.intent.action.MAIN | tail -1 | cut -d/ -f1 | tr -d '\r')
  pid=$(adb shell pidof $home | tr -d '\r')
  echo "hanging $home $pid"
  adb shell kill -STOP $pid
  for n in 1 2 3 4 5 6 7 8; do
    adb shell input tap 500 900 &
    sleep 4
    adb shell dumpsys window windows | grep -q "Application Not Responding" && break
  done
}
./gradlew :cloudy:packageAndroidDeviceTest :cloudy-shaders:packageAndroidDeviceTest
hang
look before-cloudy
./gradlew :cloudy:connectedAndroidDeviceTest -Pandroid.testInstrumentationRunnerArguments.class=com.skydoves.cloudy.PopupBackdropTest $S || r=1
look after-cloudy
hang
look before-shaders
./gradlew :cloudy-shaders:connectedAndroidDeviceTest || r=1
look after-shaders
exit $r
