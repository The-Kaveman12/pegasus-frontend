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
python3 themetest/pads.py
for p in lt-both lt-axis rt-both; do adb push $p.json /data/local/tmp/ >/dev/null; done
cnt(){ adb shell cat $C/lastrun.log | grep -ac "TT $1"; }
pl(){ D0=$(cnt dark); P0=$(cnt panel); W0=$(cnt raw); adb shell uinput /data/local/tmp/$1.json 2>&1 | head -3 | sed 's/^/RES uinput /'; sleep 9; echo "RES $V $1 (3 pulls): raw presses $(($(cnt raw)-W0)), theme switched $(($(cnt dark)-D0)), panel opened $(($(cnt panel)-P0))"; }
for V in old new; do
  adb shell am force-stop $PKG; [ $V = old ] && touch -d 2026-01-01 themetest/theme-old.qml || touch -d 2026-01-02 themetest/theme-new.qml
  adb push themetest/theme-$V.qml $D/theme.qml >/dev/null; adb shell am start -W -n $PKG/.MainActivity >/dev/null; sleep 13
  pl lt-both; pl lt-axis; pl rt-both; k $B; sleep 1; pl lt-axis
done
adb shell am force-stop $PKG; sleep 1; adb shell am start -W -n $PKG/.MainActivity >/dev/null; sleep 13
SZ=$(adb shell wm size | grep -oE "[0-9]+x[0-9]+" | tail -1); H=${SZ%x*}; W=${SZ#*x}
shot "after pulls"; tapsw(){ adb shell input tap $((W - H*9/100 - H*34/100)) $((H*935/1000)); sleep 2; }
tapsw; shot "after a tap"; k $PGD; sleep 4; k $X; sleep 2; shot "keyboard A"; k $PGD; sleep 3; shot "RT saves, panel stays closed"
k $PGD; sleep 4; k $Y; sleep 3; shot "list A"; k $B; sleep 1; k $B; sleep 2
tapsw; k $PGD; sleep 4; k $X; sleep 2; shot "keyboard B"; k $B; sleep 1; k $Y; sleep 3; shot "list B"
log END
kill $MOCK
for n in $(seq 1 $T); do convert s$n.png -resize 1000x1000 -quality 70 s$n.jpg; echo "BEGIN i$n"; base64 -w 2000 s$n.jpg; echo END; done
true
