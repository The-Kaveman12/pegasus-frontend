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



seqs(){ # a burst pattern of right/left moves
  adb shell 'for i in 1 2 3 4 5; do input keyevent 22; sleep 0.8; input keyevent 21; sleep 0.8; done'
  sleep 2; echo "RES burst from $(adb shell date +%T)"; adb shell 'input keyevent 22 21 22 21 22 21 22 21 22 21 22 21 22 21 22 21 22 21 22 21'; sleep 2; }
for V in old new; do
  adb shell am force-stop $PKG; adb push themetest/theme-$V.qml $D/theme.qml >/dev/null
  [ $V = new ] && adb push themetest/sounds/move-new.wav $D/sounds/move.wav >/dev/null || adb push themetest/sounds/move.wav $D/sounds/move.wav >/dev/null
  adb shell am start -W -n $PKG/.MainActivity >/dev/null; sleep 14; adb logcat -c; seqs
  echo "RES ==== $V"
  adb shell cat $C/lastrun.log | grep -aE "TT move|theme.qml" | grep -avE "/art/|font.ttf|restoreMode" | cut -c1-170 | sed 's/^/RES /'
  adb shell dumpsys media.audio_flinger | tr -d '\r' | grep -a -A60 "history (resolution: 50.0" | grep -a "sum(" | cut -c1-200 | sed 's/^/RES pw /'
  adb logcat -d -v time | grep -aE "AudioTrack.*stop" | tail -32 | cut -c1-190 | sed 's/^/RES log /'
done
kill $MOCK
true
