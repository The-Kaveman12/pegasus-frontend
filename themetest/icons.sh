#!/bin/bash
PKG=org.pegasus_frontend.android; D=/sdcard/pegasus-frontend/themes/tidy-tiles; C=/sdcard/Android/data/$PKG/files/pegasus-frontend
adb install -r -g app.apk; adb shell appops set $PKG MANAGE_EXTERNAL_STORAGE allow; adb root; sleep 4; adb wait-for-device; sleep 45
python3 themetest/mock.py >/dev/null 2>&1 & MOCK=$!
adb shell settings put secure immersive_mode_confirmations confirmed; adb shell settings put global hide_error_dialogs 1
false && ffmpeg -f lavfi -i "sine=f=440:d=64" -ar 48000 -ac 2 themetest/sounds/music.wav
adb shell mkdir -p $D; adb push themetest/sounds $D/; adb push themetest/theme-new.qml $D/theme.qml; adb push themetest/theme/sgdb-key.js $D/
printf 'name: Tidy Tiles\n' > theme.cfg; adb push theme.cfg $D/
adb shell am start -W -n $PKG/.MainActivity >/dev/null; sleep 20; adb shell am force-stop $PKG
printf 'general.theme: /storage/emulated/0/pegasus-frontend/themes/tidy-tiles/\n' > settings.txt; adb push settings.txt $C/settings.txt; adb shell chmod 666 $C/settings.txt
adb shell am start -W -n $PKG/.MainActivity >/dev/null; sleep 12
k(){ adb shell input keyevent $1; }

M=$(adb shell ls $D); T=0
shot(){ T=$((T+1)); adb shell screencap -p /data/local/tmp/s.png; adb pull /data/local/tmp/s.png s$T.png >/dev/null; echo "RES shot $T $1"; }
ENT=KEYCODE_ENTER; PGD=KEYCODE_PAGE_DOWN; R=KEYCODE_DPAD_RIGHT


adb shell settings put system accelerometer_rotation 0
T=0
start(){ # name
  adb shell am force-stop $PKG; k KEYCODE_HOME; sleep 4; adb logcat -c; rm -f v.mp4
  adb shell screenrecord --time-limit 12 --bit-rate 12000000 /sdcard/v.mp4 & RP=$!
  sleep 2; adb shell log -t TTMARK "start $1"; adb shell am start -n $PKG/.MainActivity >/dev/null; wait $RP; adb pull /sdcard/v.mp4 v.mp4 >/dev/null
  echo "RES == $1"; adb logcat -d -v time | grep -aE "TTMARK|START u0|Displayed|otation|StartingSurface|requestedOrientation|Letterbox" | grep -aE "TTMARK|pegasus|otation" | cut -c1-190 | head -25 | sed 's/^/RES /'
  rm -f fr_*.png; ffmpeg -hide_banner -y -i v.mp4 -vf "scale=400:400:force_original_aspect_ratio=decrease:flags=area,pad=400:400:-1:-1:magenta,select='gt(scene,0.004)+eq(n,0)',showinfo" -vsync vfr fr_%03d.png 2>&1 | grep -aoE "pts_time:[0-9.]+" | cut -d: -f2 > times.txt
  echo "RES frames $(ls fr_*.png | wc -l) times $(tr '\n' ' ' < times.txt | cut -c1-700)"
  T=$((T+1)); montage $(ls fr_*.png | head -48) -tile 8x -geometry 220x220+3+3 -background gray m.png; convert m.png -quality 60 m.jpg
  echo "BEGIN i$T"; base64 -w 2000 m.jpg; echo END
}
start "auto-rotate off, home portrait"
adb shell settings put system accelerometer_rotation 1; sleep 1; adb emu sensor set acceleration 9.8:0:0; sleep 2
start "auto-rotate on, held landscape"
adb emu sensor set acceleration -9.8:0:0; sleep 2
start "auto-rotate on, held the other way"
kill $MOCK
true
