#!/bin/bash
PKG=org.pegasus_frontend.android; S=$PKG/$PKG.ControllerButtonService
adb install -r -g app.apk; adb shell appops set $PKG MANAGE_EXTERNAL_STORAGE allow
adb root; sleep 4; adb wait-for-device; sleep 45
top(){ adb shell dumpsys activity activities | grep -m1 -E "topResumedActivity|mResumedActivity" | grep -oE "[a-z._]+/[A-Za-z0-9._]+"; }
flt(){ adb shell dumpsys accessibility | grep -iE "installed|Enabled services|Bound services|capabilities|KeyEventDispatcher|filter" | cut -c1-250 | head; }
reg='{"id":1,"command":"register","name":"Test Pad","vid":5426,"pid":1819,"bus":"usb","configuration":[{"type":100,"data":[1]},{"type":101,"data":[304,305,307,308,310,311,314,315,316,317,318]}]}'
press(){ echo "{\"id\":1,\"command\":\"inject\",\"events\":[1,$1,1,0,0,0]}{\"id\":1,\"command\":\"delay\",\"duration\":100}{\"id\":1,\"command\":\"inject\",\"events\":[1,$1,0,0,0,0]}"; }
d(){ echo "{\"id\":1,\"command\":\"delay\",\"duration\":$1}"; }
play(){ echo "$1" > p.json; adb push p.json /data/local/tmp/p.json >/dev/null; adb shell uinput /data/local/tmp/p.json; }
SET=com.android.settings
echo "RES package: $(adb shell dumpsys package $PKG | grep -c ControllerButtonService)"
adb shell am start -W -n $PKG/.MainActivity >/dev/null; sleep 12
play "$reg$(d 2500)$(press 316)$(d 4000)" & sleep 5; adb shell screencap -p /sdcard/t.png; adb pull /sdcard/t.png >/dev/null; wait $!
adb shell am start -a android.settings.SETTINGS >/dev/null; sleep 4
play "$reg$(d 2500)$(press 316)$(d 3000)"; sleep 2; echo "RES service off, home button -> $(top)"
adb shell settings put secure enabled_accessibility_services $S; adb shell settings put secure accessibility_enabled 1; sleep 4
adb shell dumpsys accessibility | grep -iE "Bound services|Crashed" | cut -c1-250 | sed 's/^/RES /'
adb logcat -c
for n in 1 2 3 4 5 6; do
  adb shell am start -a android.settings.SETTINGS >/dev/null; sleep 4; B=$(top)
  play "$reg$(d 2500)$(press 304)$(d 1500)"; sleep 1; M=$(top)
  adb shell am start -a android.settings.SETTINGS >/dev/null; sleep 3
  adb shell log -t TTMARK "home press $n"; play "$reg$(d 2500)$(press 316)$(d 5000)"; echo "RES on #$n: before $B | A button -> $M | home button -> $(top)"
done
adb logcat -d -v time | grep -E "TTMARK|START u0|Background activity|Displayed|BackgroundActivityStart|AccessibilityManagerService|AccessibilityInputFilter|InputReader.*Test Pad|EventHub.*Test Pad|KeyEventDispatcher|PhoneWindowManager|ANR|isn.t resp" | grep -v uinput | cut -c1-260 | sed 's/^/RES tl /'
adb shell am force-stop $SET
P=$(adb shell pidof $PKG | tr -d '\r'); adb shell kill -9 $P; sleep 2
adb shell am start -a android.settings.SETTINGS >/dev/null; sleep 4
play "$reg$(d 2500)$(press 316)$(d 8000)"; echo "RES after Pegasus was killed -> $(top)"
adb shell ps -A -o PID,RSS,NAME | grep pegasus | sed 's/^/RES /'
adb shell dumpsys meminfo $PKG:button | grep -E "TOTAL PSS" | sed 's/^/RES button /'
adb logcat -d | grep -E "AndroidRuntime|ControllerButton|Background activity" | tail -12 | cut -c1-220 | sed 's/^/RES log /'
convert t.png -resize 900x -quality 60 t.jpg; echo "BEGIN button-toast"; base64 -w 2000 t.jpg; echo END
true
