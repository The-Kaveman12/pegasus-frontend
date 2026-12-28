#!/bin/bash
PKG=org.pegasus_frontend.android; D=/sdcard/pegasus-frontend/themes/tidy-tiles; C=/sdcard/Android/data/$PKG/files/pegasus-frontend
adb install -r -g app.apk; adb shell appops set $PKG MANAGE_EXTERNAL_STORAGE allow; adb root; sleep 4; adb wait-for-device; sleep 45
python3 themetest/mock.py >/dev/null 2>&1 & MOCK=$!
adb shell settings put secure immersive_mode_confirmations confirmed; adb shell settings put global hide_error_dialogs 1
false && ffmpeg -f lavfi -i "sine=f=440:d=64" -ar 48000 -ac 2 themetest/sounds/music.wav
adb shell mkdir -p $D; adb push themetest/sounds $D/; adb push themetest/menus/. $D/; adb push themetest/theme/sgdb-key.js $D/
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

D1=KEYCODE_DPAD_DOWN; U1=KEYCODE_DPAD_UP; L=KEYCODE_DPAD_LEFT; n(){ for i in $(seq 1 $1); do k $2; sleep 0.25; done; }
SZ=$(adb shell wm size | grep -oE "[0-9]+x[0-9]+" | tail -1); H=${SZ%x*}; W=${SZ#*x}
shot "menu dark"; k $U1; sleep 1; k $U1; sleep 1; k $ENT; sleep 3; shot "settings dark"
n 1 $D1; k $ENT; sleep 2; shot "theme list"; k $B; sleep 1; n 4 $D1; sleep 1; shot "scrolled"; n 9 $D1; sleep 1; shot "end of list"
n 10 $U1; sleep 1; shot "controls row?"; k $ENT; sleep 3; shot "key editor or other"; k $B; sleep 2
n 1 $D1; k $ENT; sleep 3; shot "gamepad editor"; k $B; sleep 2; n 2 $D1; k $ENT; sleep 2; shot "game dirs"; k $R; sleep 1; k $ENT; sleep 2; shot "file picker"; k $B; sleep 1; k $B; sleep 2
n 6 $D1; k $ENT; sleep 2; shot "data sources"; k $ENT; sleep 1; k $B; sleep 2; shot "reload question"; k $B; sleep 1; k $B; sleep 2
shot "somewhere"; k $B; sleep 2; shot "menu again"; k $D1; sleep 1; k $ENT; sleep 3; shot "help"; k $B; sleep 2
k KEYCODE_1; sleep 1; shot "menu light"; k $U1; sleep 1; k $ENT; sleep 3; shot "settings light"; n 3 $D1; k $ENT; sleep 3; shot "key editor light"; k $B; sleep 2; n 1 $D1; k $ENT; sleep 3; shot "gamepad light"; k $B; sleep 2; n 5 $D1; sleep 1; shot "toggles light"
adb shell input tap $((W*17/100)) $((H*935/1000)); sleep 2; shot "tapped B Back"
k KEYCODE_2; sleep 2; shot "dialog light"; k $B; sleep 2; k KEYCODE_1; sleep 1; k KEYCODE_2; sleep 2; k $L; sleep 1; shot "dialog dark, ok"; k $B; sleep 1; k KEYCODE_3; sleep 2; shot "error dialog"; k $ENT; sleep 1
k KEYCODE_4; sleep 3; shot "loading dark"; k KEYCODE_6; sleep 1; k KEYCODE_5; sleep 2; shot "theme error"
adb shell cat $C/lastrun.log | grep -aE "TT |tidy-tiles" | cut -c1-230 | sort | uniq -c | sort -rn | head -60 | sed 's/^/RES log /'
kill $MOCK
for n in $(seq 1 $T); do convert s$n.png -resize 1000x1000 -quality 60 s$n.jpg; echo "BEGIN i$n"; base64 -w 2000 s$n.jpg; echo END; done
true
