#!/bin/bash
# the page on its own: a tiny app that holds nothing else
cd themetest/check; PKG=org.pegasus_frontend.android; BT=$(ls -d $ANDROID_HOME/build-tools/* | sort -V | tail -1); PL=$(ls -d $ANDROID_HOME/platforms/android-3* | sort -V | tail -1)/android.jar
mkdir -p out && javac -nowarn -source 8 -target 8 -classpath $PL -d out src/*.java 2>&1 | grep -v warning | head -20 | sed 's/^/RES javac /'
$BT/d8 --lib $PL --min-api 21 --output . $(find out -name '*.class') 2>&1 | head -5 | sed 's/^/RES d8 /'
$BT/aapt2 link -o u.apk -I $PL --manifest AndroidManifest.xml 2>&1 | head | sed 's/^/RES aapt /'; zip -q u.apk classes.dex; $BT/zipalign -f 4 u.apk a.apk
keytool -genkeypair -keystore k -storepass android -keypass android -alias a -dname CN=t -keyalg RSA -validity 99 2>/dev/null; $BT/apksigner sign --ks k --ks-pass pass:android a.apk
adb uninstall $PKG >/dev/null 2>&1; adb install -r -g a.apk | sed 's/^/RES install /'; adb root; sleep 4; adb wait-for-device; sleep 40
adb shell settings put secure immersive_mode_confirmations confirmed; adb shell settings put global hide_error_dialogs 1
T=0; shot(){ T=$((T+1)); adb shell screencap -p /data/local/tmp/s.png; adb pull /data/local/tmp/s.png s$T.png >/dev/null; echo "RES shot $T $1"; }
adb push pad.json touch.json /data/local/tmp/ >/dev/null
open(){ adb shell "am start -n $PKG/.ControllerCheckActivity -a android.intent.action.VIEW -d 'pegasus-controller-check://open?dark=$1'" >/dev/null; sleep 4; }
adb shell settings put system user_rotation 1; adb shell settings put system accelerometer_rotation 0
adb logcat -c; open 1; shot "first open"
adb shell uinput /data/local/tmp/pad.json & sleep 6; shot "with controller"; wait $!; sleep 2
adb shell am start -a android.settings.SETTINGS >/dev/null; sleep 3
adb shell dumpsys activity services $PKG | grep -E "isForeground|ServiceRecord" | head -3 | sed 's/^/RES service /'
adb shell uinput /data/local/tmp/touch.json; sleep 2   # touchscreen comes and goes while another app is in front
open 1; shot "back: seen in background"
adb shell uinput /data/local/tmp/touch.json & sleep 5; shot "touches on the page"; wait $!
adb shell cat /data/data/$PKG/shared_prefs/controller_check.xml | sed 's/&quot;/"/g; s/\\n/\n/g' | head -120 | sed 's/^/RES pref /'
for n in 1 2 3 4 5 6; do adb shell input keyevent KEYCODE_DPAD_DOWN; done; sleep 1; shot "scrolled with the dpad"
adb shell am force-stop $PKG; open 0; shot "light, after restart"
adb shell input keyevent KEYCODE_DPAD_UP; adb shell input keyevent KEYCODE_DPAD_UP; adb shell input keyevent KEYCODE_DPAD_UP; for n in 1 2 3 4 5 6; do adb shell input keyevent KEYCODE_DPAD_UP; done; adb shell input keyevent KEYCODE_ENTER; sleep 1; shot "copied?"
adb shell input keyevent KEYCODE_DPAD_RIGHT; adb shell input keyevent KEYCODE_ENTER; sleep 1; shot "read more without usb"; adb shell input keyevent KEYCODE_BACK; sleep 3; adb shell dumpsys activity services $PKG | grep -c ServiceRecord | sed 's/^/RES services after closing: /'
adb logcat -d | grep -aE "AndroidRuntime|FATAL|ControllerCheck" | head -20 | cut -c1-220 | sed 's/^/RES log /'
for n in $(seq 1 $T); do convert s$n.png -resize 1000x1000 -quality 70 s$n.jpg; echo "BEGIN i$n"; base64 -w 2000 s$n.jpg; echo END; done
true
