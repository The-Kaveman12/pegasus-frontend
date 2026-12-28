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
shot "menu dark"; k $D1; sleep 1; k $ENT; sleep 3; shot "help"; n 6 $D1; sleep 2; shot "help down"; k $B; sleep 2; k $U1; sleep 1; k $ENT; sleep 3; shot "settings"
k $ENT; sleep 2; shot "languages"; k $B; sleep 1; n 3 $D1; k $ENT; sleep 3; k $D1; sleep 1; shot "keys"; k $B; sleep 2
reg='{"id":1,"command":"register","name":"Test Pad","vid":5426,"pid":1819,"bus":"usb","configuration":[{"type":100,"data":[1]},{"type":101,"data":[304,305,307,308,310,311,314,315,316,317,318]}]}{"id":1,"command":"delay","duration":70000}'
echo "$reg" > p.json; adb push p.json /data/local/tmp/ >/dev/null; adb shell uinput /data/local/tmp/p.json >/dev/null 2>&1 & sleep 4
k $D1; k $ENT; sleep 3; shot "gamepad"; k $D1; sleep 1; k $D1; k $D1; sleep 1; shot "gamepad fields"; k KEYCODE_1; sleep 1; shot "gamepad light"
adb shell input tap $((W*17/100)) $((H*935/1000)); sleep 2; shot "tapped Back: settings light"
n 2 $D1; k $ENT; sleep 2; shot "dirs light"; k $R; sleep 1; k $ENT; sleep 2; shot "picker light"; k $B; sleep 1; k $B; sleep 2; k $B; sleep 2; shot "menu"
adb shell cat $C/lastrun.log | grep -aE "TT |tidy-tiles" | cut -c1-230 | sort | uniq -c | sort -rn | head -60 | sed 's/^/RES log /'
kill $MOCK
for n in $(seq 1 $T); do convert s$n.png -resize 1000x1000 -quality 60 s$n.jpg; echo "BEGIN i$n"; base64 -w 2000 s$n.jpg; echo END; done
true
