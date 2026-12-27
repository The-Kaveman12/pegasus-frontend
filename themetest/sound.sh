#!/bin/bash
PKG=org.pegasus_frontend.android; D=/sdcard/pegasus-frontend/themes/tidy-tiles; C=/sdcard/Android/data/$PKG/files/pegasus-frontend
adb install -r -g app.apk; adb shell appops set $PKG MANAGE_EXTERNAL_STORAGE allow; adb root; sleep 4; adb wait-for-device; sleep 45
adb shell settings put secure immersive_mode_confirmations confirmed; adb shell settings put global hide_error_dialogs 1
ffmpeg -y -loglevel error -f lavfi -i "sine=f=440:d=64" -ar 48000 -ac 2 themetest/sounds/music.wav
adb shell mkdir -p $D; adb push themetest/sounds $D/; adb push themetest/theme-new.qml $D/theme.qml; adb push themetest/theme/sgdb-key.js $D/
printf 'name: Tidy Tiles\n' > theme.cfg; adb push theme.cfg $D/
adb shell am start -W -n $PKG/.MainActivity >/dev/null; sleep 20; adb shell am force-stop $PKG
printf 'general.theme: /storage/emulated/0/pegasus-frontend/themes/tidy-tiles/\n' > settings.txt; adb push settings.txt $C/settings.txt; adb shell chmod 666 $C/settings.txt
adb shell am start -W -n $PKG/.MainActivity >/dev/null; sleep 12
k(){ adb shell input keyevent $1; }
P=$(adb shell pidof $PKG | tr -d '\r')
act(){ echo "RES $1: active tracks $(adb shell dumpsys media.audio_flinger | tr -d '\r' | grep -aE "^ +[SF ]*[0-9]+ +(yes|no) +$P " | grep -c yes), focus $(adb shell dumpsys activity activities | grep -m1 topResumedActivity | grep -oE '[a-z._]+/[A-Za-z0-9._]+')"; }
act "menu"; k KEYCODE_DPAD_RIGHT; sleep 2; act "after move"
k KEYCODE_ENTER; sleep 1.5; act "key art"; sleep 5; act "in game"; sleep 5; act "in game later"
adb shell am start -n $PKG/.MainActivity >/dev/null; sleep 4; act "back in menu"
k KEYCODE_HOME; sleep 3; act "phone home screen"; adb shell am start -n $PKG/.MainActivity >/dev/null; sleep 4; act "back again"
adb shell cmd statusbar expand-notifications; sleep 3; act "notification shade"; adb shell cmd statusbar collapse; sleep 2; act "shade closed"
sleep 64; act "after a full loop"
k KEYCODE_SLEEP; sleep 4; act "screen off"; k KEYCODE_WAKEUP; sleep 1; adb shell wm dismiss-keyguard; sleep 5; act "screen on"
adb shell cat $C/lastrun.log | grep -aE "TT |undEffect" | sed 's/^/RES /'
adb shell dumpsys media.audio_flinger | grep -aE " $P " | head -5 | cut -c1-160 | sed 's/^/RES raw /'
true
