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



stat(){ # name, moves expected
  sleep 2; N=$(adb shell cat $C/lastrun.log | grep -ac "TT $V move"); F=$(adb logcat -d | grep -aE "AudioTrack.*stop\(" | grep -aoE "with [0-9]+ frames" | awk '{s+=$2} END {print s/9600}')
  echo "RES $V $1: moves $((N-N0)), sounds played $F, slowest $(adb shell cat $C/lastrun.log | grep -a "TT $V move" | tail -n +$((N0+1)) | awk '{print $NF}' | sort -n | tail -1) ms"
  adb shell cat $C/lastrun.log | grep -a "TT $V move" | tail -n +$((N0+1)) | awk '{t=$(NF-2); if(p) printf "%d ",t-p; p=t} END {print ""}' | sed 's/^/RES      gaps ms: /'
  N0=$N; adb logcat -c; }
S=0
for V in old new old new; do
  S=$((S+1)); adb shell am force-stop $PKG; touch -d "2026-01-0$S" themetest/theme-$V.qml; adb push themetest/theme-$V.qml $D/theme.qml >/dev/null
  adb shell am start -W -n $PKG/.MainActivity >/dev/null; sleep 14; adb logcat -c; N0=0
  adb shell 'for i in 1 2 3 4 5; do input keyevent 22; sleep 0.8; input keyevent 21; sleep 0.8; done'; stat "slow"
  adb shell 'for i in 1 2 3 4 5 6 7 8 9 10; do input keyevent 22; sleep 0.07; input keyevent 21; sleep 0.07; done'; stat "steady"
  adb shell 'for i in 1 2 3 4 5 6 7 8 9 10; do input keyevent 22; input keyevent 21; done'; stat "brisk"
  adb shell 'input keyevent 22 21 22 21 22 21 22 21 22 21 22 21 22 21 22 21 22 21 22 21'; stat "very fast"
  adb shell cat $C/lastrun.log | grep -aE "theme.qml" | grep -avE "/art/|font.ttf|restoreMode" | cut -c1-170 | sort | uniq -c | head -5 | sed 's/^/RES warn /'
done
adb shell cat $C/lastrun.log | grep -aE "TT new move" | tail -45 | cut -c1-60 | uniq -c | head -3 | sed 's/^/RES /'
kill $MOCK
true
