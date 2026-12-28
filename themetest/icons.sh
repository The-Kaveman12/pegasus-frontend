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
LT=KEYCODE_PAGE_UP
shot "first start, dark"; k $R; k $R; k KEYCODE_DPAD_DOWN; sleep 2; shot "dark, moved"
k $PGD; sleep 4; shot "dark icons"; k $X; sleep 2; shot "dark keyboard"; k $B; sleep 1; k $Y; sleep 4; k $DN; sleep 3; shot "dark key art list"; k $B; sleep 1; k $B; sleep 2
k $Y; sleep 2; shot "dark hidden page, empty"; k $Y; sleep 2
k $LT; sleep 2; shot "LT: light"; k $PGD; sleep 4; shot "light icons"; k $X; sleep 2; shot "light keyboard"; k $B; sleep 1; k $Y; sleep 4; shot "light key art"; k $B; sleep 1; k $B; sleep 2
adb shell am force-stop $PKG; sleep 1; adb shell am start -W -n $PKG/.MainActivity >/dev/null; sleep 12; shot "restart: stays light"
SZ=$(adb shell wm size | grep -oE "[0-9]+x[0-9]+" | tail -1); H=${SZ%x*}; W=${SZ#*x}; echo "RES size $W x $H"
# switch pill sits left of the clock pill, bottom right
adb shell input tap $((W - H*9/100 - H*34/100)) $((H*935/1000)); sleep 2; shot "tapped switch: dark"
k 104; sleep 2; shot "L2 key: light"; k 104; sleep 2; shot "L2 key: dark"
adb shell am force-stop $PKG; sleep 1; adb shell am start -W -n $PKG/.MainActivity >/dev/null; sleep 12; shot "restart: stays dark"
k KEYCODE_E; sleep 2; shot "page 2, dark"; k KEYCODE_Q; sleep 2; k $ENT; sleep 0.4; shot "launching"
log A
adb logcat -d | grep -aE "E AndroidRuntime|FATAL" | head -8 | cut -c1-200 | sed 's/^/RES log /'
kill $MOCK
for n in $(seq 1 $T); do convert s$n.png -resize 1000x1000 -quality 70 s$n.jpg; echo "BEGIN i$n"; base64 -w 2000 s$n.jpg; echo END; done
true
