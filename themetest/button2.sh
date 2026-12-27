#!/bin/bash
PKG=org.pegasus_frontend.android; S=$PKG/$PKG.ControllerButtonService
adb install -r -g app.apk; adb shell appops set $PKG MANAGE_EXTERNAL_STORAGE allow
adb root; sleep 4; adb wait-for-device; sleep 40
adb shell settings put secure immersive_mode_confirmations confirmed
echo "RES android $(adb shell getprop ro.build.version.release)"
top(){ adb shell dumpsys activity activities | grep -m1 -E "topResumedActivity|mResumedActivity" | grep -oE "[a-z._]+/[A-Za-z0-9._]+"; }
flags(){ adb shell dumpsys accessibility | grep -iE "Bound services|Enabled services|Crashed services" | cut -c1-230 | sed 's/^/RES    /'; }
reg='{"id":1,"command":"register","name":"Test Pad","vid":5426,"pid":1819,"bus":"usb","configuration":[{"type":100,"data":[1]},{"type":101,"data":[304,305,307,308,310,311,314,315,316,317,318]}]}'
d(){ echo "{\"id\":1,\"command\":\"delay\",\"duration\":$1}"; }
press(){ echo "{\"id\":1,\"command\":\"inject\",\"events\":[1,316,1,0,0,0]}$(d 100){\"id\":1,\"command\":\"inject\",\"events\":[1,316,0,0,0,0]}"; }
starts(){ adb logcat -d | grep -cE "START u0 .*MainActivity.* from uid 1[0-9]{4}"; }
on(){ adb shell settings put secure enabled_accessibility_services $S; adb shell settings put secure accessibility_enabled 1; }
off(){ adb shell settings put secure enabled_accessibility_services '""'; adb shell settings put secure accessibility_enabled 0; }
play(){ echo "$1" > p.json; adb push p.json /data/local/tmp/p.json >/dev/null; adb shell uinput /data/local/tmp/p.json & PP=$!; }
sett(){ adb shell am start -a android.settings.SETTINGS >/dev/null; }
adb shell am start -W -n $PKG/.MainActivity >/dev/null; sleep 12
echo "RES case A: controller attached first, then listener switched on"
for n in 1 2; do
  off; sleep 2; sett; adb logcat -c
  play "$reg$(d 14000)$(press)$(d 9000)$(press)$(d 9000)"; sleep 4; on; sleep 4; flags
  sleep 11; echo "RES A$n press 1: starts $(starts), on screen $(top)"
  sett; sleep 8; echo "RES A$n press 2: starts $(starts), on screen $(top)"; wait $PP
done
echo "RES case B: unplugged and plugged in again, listener left on"
sett; sleep 2; adb logcat -c; play "$reg$(d 4000)$(press)$(d 7000)"; wait $PP; echo "RES B: starts $(starts), on screen $(top)"
echo "RES case C: app reinstalled over itself, controller attached"
sett; adb logcat -c; play "$reg$(d 25000)$(press)$(d 8000)"; sleep 2; adb install -r app.apk; sleep 5; flags; wait $PP; echo "RES C: starts $(starts), on screen $(top)"
echo "RES case D: listener off, press inside Pegasus"
off; adb shell am start -n $PKG/.MainActivity >/dev/null; sleep 8; play "$reg$(d 3000)$(press)$(d 5000)"; sleep 5; adb shell screencap -p /sdcard/t.png; adb pull /sdcard/t.png >/dev/null; wait $PP; echo "RES D on screen $(top)"
adb logcat -d | grep -E "E AndroidRuntime|FATAL" | head -5 | sed 's/^/RES log /'
convert t.png -resize 900x -quality 60 t.jpg; echo "BEGIN toast-$1"; base64 -w 2000 t.jpg; echo END
true
