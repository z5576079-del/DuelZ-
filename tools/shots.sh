#!/usr/bin/env bash
set -e
mkdir -p shots
adb install -r app/build/outputs/apk/debug/*.apk
adb shell pm grant com.lightwars.ar android.permission.CAMERA
adb shell settings put secure immersive_mode_confirmations confirmed
for s in loading home homeback armory skins lobby match ads fire sniper training result; do
  adb shell am force-stop com.lightwars.ar
  adb shell am start -W -n com.lightwars.ar/.MainActivity --es preview $s
  if [ $s = loading ]; then sleep 5; else sleep 6; fi
  adb exec-out screencap -p > shots/$s.png
done
adb logcat -d -s AndroidRuntime:E | tail -40
