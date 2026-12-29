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
K(){ for x in "$@"; do adb shell input keyevent $x; done; }; E=KEYCODE_ENTER; RT=KEYCODE_DPAD_RIGHT
prefs(){ adb shell cat /data/data/$PKG/shared_prefs/controller_check.xml | grep -o 'touch_test_pending" value="[a-z]*"' | sed "s/^/RES $1 /"; }
adb logcat -c; open 1; shot "page"
K $RT $RT $RT $E; sleep 2; prefs "during:"; shot "test on"
adb shell uinput /data/local/tmp/touch.json & sleep 4; adb shell input tap 1700 300; sleep 1; shot "dots"; wait $!; sleep 1
SZ=$(adb shell wm size | grep -oE "[0-9]+x[0-9]+" | tail -1); H=${SZ%x*}; W=${SZ#*x}
adb shell uiautomator dump /sdcard/u.xml >/dev/null; B=$(adb shell cat /sdcard/u.xml | grep -oE 'text="Stop"[^>]*bounds="\[[0-9]+,[0-9]+\]\[[0-9]+,[0-9]+\]"' | grep -oE '[0-9]+' | tail -4 | tr '\n' ' '); set -- $B; echo "RES stop at $B"
adb shell input tap $((($1+$3)/2)) $((($2+$4)/2)); sleep 2; shot "stopped"; prefs "after stop:"
open 0; K $E; sleep 1; K $RT $RT $RT $RT; adb shell input tap $((W*68/100)) $((H*10/100)); sleep 2; shot "light, again"; K KEYCODE_HOME; sleep 2; prefs "after home:"
open 0; adb shell input tap $((W*68/100)) $((H*10/100)); sleep 2; adb shell am force-stop $PKG; sleep 1; prefs "after kill:"; open 0; sleep 2; prefs "after reopening:"
adb shell input tap $((W*68/100)) $((H*10/100)); sleep 35; prefs "after 35 s:"; shot "timed out"
adb shell cat /data/data/$PKG/shared_prefs/controller_check.xml | grep -A40 'name="test"' | sed 's/&#10;/\n/g' | head -40 | sed 's/^/RES t /'
adb logcat -d | grep -aE "FakePart" | sed 's/.*FakePart: /RES fake /'
adb logcat -d | grep -aE "FATAL|E AndroidRuntime" | head -20 | cut -c1-200 | sed 's/^/RES log /'
for n in $(seq 1 $T); do convert s$n.png -resize 1000x1000 -quality 70 s$n.jpg; echo "BEGIN i$n"; base64 -w 2000 s$n.jpg; echo END; done
true
