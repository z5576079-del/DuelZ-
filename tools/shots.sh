#!/usr/bin/env bash
set -e
mkdir -p shots
adb install -r app/build/outputs/apk/debug/*.apk
adb shell pm grant com.lightwars.ar android.permission.CAMERA
adb shell settings put secure immersive_mode_confirmations confirmed
for s in loading home armory lobby match ads result; do
  adb shell am force-stop com.lightwars.ar
  adb shell am start -W -n com.lightwars.ar/.MainActivity --es preview $s
  if [ $s = loading ]; then sleep 1; else sleep 6; fi
  adb exec-out screencap -p > shots/$s.png
  if [ $s = match ]; then adb shell dumpsys activity top | grep -E "CameraFeed|GameView|FrameLayout" | tail -6; adb logcat -d -s DuelZ | tail -5; fi
done
adb logcat -d -s AndroidRuntime:E | tail -40
