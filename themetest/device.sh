#!/bin/bash
# usage: device.sh old|new
V=$1; PKG=org.pegasus_frontend.android
adb install -r -g app.apk
adb shell appops set $PKG MANAGE_EXTERNAL_STORAGE allow
D=/sdcard/pegasus-frontend; adb shell mkdir -p $D/themes/tidy-tiles/art
adb push themetest/theme-$V.qml $D/themes/tidy-tiles/theme.qml
adb push themetest/theme/sgdb-key.js $D/themes/tidy-tiles/
adb push themetest/theme/art/owngame.png $D/themes/tidy-tiles/art/clock.png
printf 'name: Tidy Tiles\n' > theme.cfg; adb push theme.cfg $D/themes/tidy-tiles/
printf 'general.theme: /storage/emulated/0/pegasus-frontend/themes/tidy-tiles/\ngeneral.fullscreen: true\n' > settings.txt; adb push settings.txt $D/
adb shell settings put system accelerometer_rotation 0
now(){ adb shell date +%s%3N | tr -d '\r'; }
mark(){ adb shell log -t TTMARK "$*"; }
waitlog(){ for i in $(seq 1 $2); do adb logcat -d | grep -q "$1" && return; sleep 0.5; done; echo "TIMEOUT waiting for $1"; }
rec(){ adb shell screenrecord --size 960x432 --time-limit $2 /sdcard/$1.mp4 & }
for n in 1 2; do
  adb shell am force-stop $PKG; sleep 2; adb logcat -c
  rec start$n 12; sleep 1; mark start; adb shell am start -W -n $PKG/.MainActivity | grep -E "TotalTime|Error"
  waitlog "TT theme ready" 120; wait
  echo "== $V cold start $n"; adb logcat -d -v time | grep -E "TTMARK|TT theme"
done
adb shell screencap -p /sdcard/grid.png
adb logcat -c
# pick the app called Clock with the keyboard: it sorts early
rec launch1 14; sleep 1
for k in $(seq 1 ${CLOCK_POS:-0}); do adb shell input keyevent KEYCODE_DPAD_RIGHT; sleep 0.15; done
sleep 1; mark press; adb shell input keyevent KEYCODE_ENTER; sleep 7
mark return; adb shell am start -n $PKG/.MainActivity; wait
rec launch2 12; sleep 1; mark press2; adb shell input keyevent KEYCODE_ENTER; sleep 7; mark return2; adb shell am start -n $PKG/.MainActivity; wait
echo "== $V launches"; adb logcat -d -v time | grep -E "TTMARK|TT |theme.qml|FATAL|has died|Displayed"
adb shell cat $D/lastrun.log
adb shell ls $D $D/theme_settings
for f in start2 launch1 launch2; do adb pull /sdcard/$f.mp4 >/dev/null; done; adb pull /sdcard/grid.png >/dev/null
b(){ echo "BEGIN $V-$1"; base64 -w 2000 $1.jpg; echo END; }
convert grid.png -resize 900x -quality 60 grid.jpg; b grid
for f in start2 launch1 launch2; do ffmpeg -loglevel error -y -i $f.mp4 -vf "fps=3,scale=320:-1,tile=5x7" -frames:v 1 -q:v 6 $f.jpg && b $f; done
true
