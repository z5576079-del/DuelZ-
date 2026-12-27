#!/usr/bin/env bash
set -e
mkdir -p shots
adb install -r app/build/outputs/apk/release/*.apk
adb shell pm grant com.duelz.game android.permission.CAMERA
adb shell settings put secure immersive_mode_confirmations confirmed
for s in loading home homeback armory skins lobby match ads fire sniper training result; do
  adb shell am force-stop com.duelz.game
  adb shell am start -W -n com.duelz.game/com.lightwars.ar.MainActivity --es preview $s
  if [ $s = loading ]; then sleep 5; else sleep 6; fi
  adb exec-out screencap -p > shots/$s.png
done
# latihan dengan HP virtual dipegang landscape (sumbu X perangkat ke atas)
i=1
for g in "9.81:0:0.5" "-9.81:0:0.5"; do
  adb shell am force-stop com.duelz.game
  adb emu sensor set acceleration $g
  adb emu sensor set gyroscope 0:0:0
  sleep 3
  adb shell am start -W -n com.duelz.game/com.lightwars.ar.MainActivity --es preview training
  sleep 8
  adb exec-out screencap -p > shots/tegak$i.png
  adb shell dumpsys input | grep -m1 -i "SurfaceOrientation" || true
  i=$((i+1))
done
# perang sungguhan: aplikasi jadi host, skrip di komputer jadi pemain kedua
adb shell am force-stop com.duelz.game
adb logcat -c
adb shell am start -W -n com.duelz.game/com.lightwars.ar.MainActivity --es preview hosttest
sleep 6
adb forward tcp:47820 tcp:47820
python3 tools/netclient.py || echo "UJI-PERANG GAGAL"
adb logcat -d -s DuelZ:I | tail -8
echo "--- crash ---"
adb logcat -d -s AndroidRuntime:E | tail -40
