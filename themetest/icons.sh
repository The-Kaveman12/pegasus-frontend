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
k $R; sleep 1; k $PGD; sleep 4; shot "edit panel"
k $X; sleep 3; shot "rename, keyboard open"
for n in $(seq 1 12); do k KEYCODE_DEL; done; sleep 1; echo "RES still open after extra backspaces: $(adb shell cat $C/lastrun.log | grep -a 'TT open' | tail -1)"
adb shell input text "Zebra%sCam"; sleep 1; shot "typed name"; k $ENT; sleep 3; shot "renamed, sorted under Z"
k $PGD; sleep 4; k $Y; sleep 4; shot "key art list"
k $DN; sleep 2; k $DN; sleep 2; k $DN; sleep 2; shot "Deluxe highlighted with preview"
k $ENT; sleep 4; shot "back on grid"; k $ENT; sleep 2; shot "launch with new source"; sleep 6; adb shell am start -n $PKG/.MainActivity >/dev/null; sleep 4
k $PGD; sleep 4; shot "icons follow the source"; k $Y; sleep 3; shot "source remembered"
k $X; sleep 2; k KEYCODE_MOVE_END; for n in $(seq 1 25); do k KEYCODE_DEL; done; adb shell input text "Halo"; k $ENT; sleep 4; shot "searched Halo"
k $B; sleep 1; k $B; sleep 1; shot "closed"
adb shell am force-stop $PKG; sleep 1; adb shell am start -W -n $PKG/.MainActivity >/dev/null; sleep 12; shot "after restart"
k $PGD; sleep 4; k $Y; sleep 3; k KEYCODE_DPAD_UP; sleep 1; k $ENT; sleep 3
k $PGD; sleep 4; k $X; sleep 2; k $B; sleep 2; shot "B goes back to icons"; k $B; sleep 1
# touch: hints for rename, then original name
k $PGD; sleep 4; adb exec-out screencap -p > h.png; W=$(identify -format %w h.png); H=$(identify -format %h h.png)
echo "RES screen $W x $H"; adb shell input tap $((W*${TX:-433}/1000)) $((H*${TY:-880}/1000)); sleep 3; shot "tapped the rename hint"
[ "$(adb shell cat $C/lastrun.log | grep -a 'TT mode' | tail -1 | grep -c name)" = 1 ] || k $X; sleep 2; adb shell ime list -s >/dev/null; k KEYCODE_ESCAPE; sleep 1; k $X; sleep 2
k KEYCODE_MOVE_END; for n in $(seq 1 25); do k KEYCODE_DEL; done; k $ENT; sleep 3; shot "empty name restores original"
adb shell cat $C/lastrun.log | grep -aE "TT |theme.qml" | grep -avE "/art/|font.ttf|restoreMode" | cut -c1-250 | sed 's/^/RES /'
adb logcat -d | grep -aE "E AndroidRuntime|FATAL" | head -8 | cut -c1-200 | sed 's/^/RES log /'
kill $MOCK
for n in $(seq 1 $T); do convert s$n.png -resize 640x640 -quality 60 s$n.jpg; echo "BEGIN i$n"; base64 -w 2000 s$n.jpg; echo END; done
true
