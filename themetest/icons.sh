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

B=KEYCODE_ESCAPE; DN=KEYCODE_DPAD_DOWN; X=KEYCODE_I; Y=KEYCODE_F
log(){ adb shell cat $C/lastrun.log | grep -aE "TT |theme.qml" | grep -avE "/art/|font.ttf|restoreMode|TT typed .*[a-z]$" | cut -c1-230 | sed "s/^/RES $1 /"; }
del(){ for n in $(seq 1 $1); do k KEYCODE_DEL; done; }
k $R; sleep 1; k $PGD; sleep 4; shot "edit panel"; k $X; sleep 2; shot "rename keyboard"
del 12; sleep 1; k $ENT; k $R; k $ENT; k $DN; k $ENT; sleep 1; shot "typed with dpad: Qws"
del 5; adb shell input text "Zebra%sCam"; sleep 1; k $PGD; sleep 3; shot "renamed, sorted under Z"
k $PGD; sleep 4; k $Y; sleep 4; shot "key art list"
k $DN; sleep 2; k $DN; sleep 2; k $DN; sleep 2; shot "game 8 or 9 highlighted with preview"
k $ENT; sleep 4; shot "back on grid"; k $ENT; sleep 2; shot "launch with new source"; sleep 6; adb shell am start -n $PKG/.MainActivity >/dev/null; sleep 4
k $PGD; sleep 4; shot "icons follow the source"; k $Y; sleep 3; shot "source remembered"
k $X; sleep 2; del 25; adb shell input text "Halo"; sleep 1; shot "search keyboard"; k $PGD; sleep 4; shot "searched Halo"
k $B; sleep 1; k $B; sleep 1; log A
adb shell am force-stop $PKG; sleep 1; adb shell am start -W -n $PKG/.MainActivity >/dev/null; sleep 12; shot "after restart"
# go to the renamed app (last one): page 2, then right to the end
k KEYCODE_E; sleep 1; for n in $(seq 1 6); do k $R; done; sleep 1; shot "last app"
k $PGD; sleep 4; k $Y; sleep 3; k KEYCODE_DPAD_UP; sleep 1; k $ENT; sleep 3
k $PGD; sleep 4; k $X; sleep 2; k $B; sleep 2; shot "B goes back to icons"; k $B; sleep 1
k $PGD; sleep 4; adb shell input tap 960 953; sleep 2; shot "touch: tapped Rename"
adb shell input tap 420 420; adb shell input tap 1200 850; sleep 1; shot "touch: tapped a key and space"
k KEYCODE_Q >/dev/null; del 30; k $PGD; sleep 3; shot "empty name restores original"
log B
adb logcat -d | grep -aE "E AndroidRuntime|FATAL" | head -8 | cut -c1-200 | sed 's/^/RES log /'
kill $MOCK
for n in $(seq 1 $T); do convert s$n.png -resize 640x640 -quality 60 s$n.jpg; echo "BEGIN i$n"; base64 -w 2000 s$n.jpg; echo END; done
true
