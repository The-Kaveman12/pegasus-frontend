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
adb push themetest/photo.jpg /sdcard/Pictures/photo.jpg; adb shell content call --uri content://media --method scan_volume --arg external_primary >/dev/null
k $R; sleep 1; k $PGD; sleep 5; shot "picker for Camera"
k KEYCODE_DPAD_UP; k $R; k $R; k $R; sleep 1; shot "4th item highlighted"
k $ENT; sleep 3; shot "chosen"
k $R; sleep 1; k $PGD; sleep 5; k KEYCODE_E; sleep 4; shot "Chrome, next match"; k KEYCODE_ESCAPE; sleep 2; shot "closed again"
k $PGD; sleep 4; k $ENT; sleep 6; shot "phone picker"
adb shell uiautomator dump /data/local/tmp/u.xml >/dev/null; adb pull /data/local/tmp/u.xml >/dev/null
python3 - <<'P' > tap.txt
import re
x=open('u.xml').read(); best=None
for n in re.findall(r'<node [^>]*>',x):
    d=re.search(r'content-desc="([^"]*)"',n).group(1); t=re.search(r' text="([^"]*)"',n).group(1); b=list(map(int,re.findall(r'\d+',re.search(r'bounds="([^"]*)"',n).group(1))))
    if re.search(r'Photo taken|photo\.jpg|^Photo|Media item',d+' '+t) and b[2]-b[0]>60 and b[3]-b[1]>30 and 'Photos' not in t and best is None: best=b
print(*( [(best[0]+best[2])//2,(best[1]+best[3])//2] if best else ['none']))
P
echo "RES tap $(cat tap.txt)"; adb shell input tap $(cat tap.txt); sleep 7; shot "after picking a photo"
adb shell ls -la $D/icons | sed 's/^/RES file /'
sleep 1; adb push themetest/tall.png /sdcard/Pictures/tall.png; adb shell content call --uri content://media --method scan_volume --arg external_primary >/dev/null
k $PGD; sleep 4; k $ENT; sleep 6; shot "phone picker again"; adb shell input tap $(cat tap.txt); sleep 7; shot "Chrome replaced by tall png"
adb shell ls -la $D/icons | sed 's/^/RES file2 /'
k $R; sleep 1; k $PGD; sleep 4; k $ENT; sleep 5; k KEYCODE_BACK; sleep 4; shot "phone picker cancelled"
k KEYCODE_BACK; sleep 2; shot "Back closes only the panel"
# touch: long press the first tile
W=$(adb shell wm size | grep -oE '[0-9]+x[0-9]+' | head -1); H=${W#*x}; S=${W%x*}; X=$((H*223/900)); Y=$((S*110/405))
adb shell input swipe $X $Y $X $Y 1200; sleep 5; shot "long press Calendar"; k KEYCODE_ESCAPE; sleep 1
k $R; sleep 1; k $ENT; sleep 1.6; shot "launch Camera"; sleep 6; adb shell am start -n $PKG/.MainActivity >/dev/null; sleep 3
kill $MOCK; adb shell am force-stop $PKG; sleep 1; adb shell am start -W -n $PKG/.MainActivity >/dev/null; sleep 12; shot "restart, art server off"
k $PGD; sleep 4; shot "picker, server off"; k $R; sleep 1; k $ENT; sleep 3; shot "reset Camera to original"
adb shell cat $C/lastrun.log | grep -aE "TT |theme.qml" | grep -avE "/art/|font.ttf|restoreMode" | cut -c1-250 | sed 's/^/RES /'
adb logcat -d | grep -aE "E AndroidRuntime|FATAL|W PickIcon|W System.err" | head -8 | cut -c1-200 | sed 's/^/RES log /'
for n in $(seq 1 $T); do convert s$n.png -resize 640x640 -quality 60 s$n.jpg; echo "BEGIN i$n"; base64 -w 2000 s$n.jpg; echo END; done
true
