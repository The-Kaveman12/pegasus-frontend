#!/bin/bash
PKG=org.pegasus_frontend.android; D=/sdcard/pegasus-frontend/themes/tidy-tiles; C=/sdcard/Android/data/$PKG/files/pegasus-frontend
adb install -r -g app.apk; adb shell appops set $PKG MANAGE_EXTERNAL_STORAGE allow; adb root; sleep 4; adb wait-for-device; sleep 45
adb shell settings put secure immersive_mode_confirmations confirmed; adb shell settings put global hide_error_dialogs 1
adb shell mkdir -p $D; adb push themetest/sounds $D/; adb push themetest/theme-new.qml $D/theme.qml; adb push themetest/theme/sgdb-key.js $D/
printf 'name: Tidy Tiles\n' > theme.cfg; adb push theme.cfg $D/
adb shell am start -W -n $PKG/.MainActivity >/dev/null; sleep 20; adb shell am force-stop $PKG
printf 'general.theme: /storage/emulated/0/pegasus-frontend/themes/tidy-tiles/\n' > settings.txt; adb push settings.txt $C/settings.txt; adb shell chmod 666 $C/settings.txt
adb shell am start -W -n $PKG/.MainActivity >/dev/null; sleep 12
k(){ adb shell input keyevent $1; }
k KEYCODE_DPAD_LEFT; sleep 1.5; adb shell log -t TTMARK edge-done
k KEYCODE_DPAD_RIGHT; sleep 1.5; k KEYCODE_DPAD_RIGHT; sleep 1.5
adb shell "input keyevent 22; input keyevent 21; input keyevent 22; input keyevent 21; input keyevent 22"; sleep 2
adb shell dumpsys media.audio_flinger | grep -aE "Standby|Total writes|Frames written|Tracks of which|Signal power|dBFS" | head -20 | sed 's/^/RES af /'
k KEYCODE_ENTER; sleep 0.5; k KEYCODE_DPAD_RIGHT; sleep 7; adb shell am start -n $PKG/.MainActivity >/dev/null; sleep 4; k KEYCODE_DPAD_RIGHT; sleep 2
adb shell cat $C/lastrun.log | grep -aE "TT |theme.qml|ultimedia|oundEffect|rror" | sed 's/^/RES /'
adb shell dumpsys media.audio_flinger | grep -aE "dBFS|[0-9]: +-?[0-9.]+ .*-[0-9]+\." | tail -20 | sed 's/^/RES pw /'
adb logcat -d | grep -aiE "opensl|AudioTrack|soundeffect|libOpenSLES" | tail -12 | cut -c1-200 | sed 's/^/RES log /'
true
