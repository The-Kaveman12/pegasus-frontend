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
prefs(){ echo "RES $1 $(adb shell cat /data/data/$PKG/shared_prefs/controller_check.xml | grep -oE 'touch_test_pending" value="[a-z]*"|(old|new)_setting">[0-9a-f]*' | tr '\n' ' ') | controller: $(adb shell cat /data/data/$PKG/shared_prefs/fake.xml | grep -oE '>[0-9a-f]{20}|value="[0-9]"' | tr '\n' ' ')"; }
SZ=$(adb shell wm size | grep -oE "[0-9]+x[0-9]+" | tail -1); H=${SZ%x*}; W=${SZ#*x}; tap(){ adb shell input tap $((W*$1/1000)) $((H*$2/1000)); }
( cd fake; mkdir -p out; javac -nowarn -source 8 -target 8 -classpath $PL -d out Main.java 2>&1 | grep -v warning | sed 's/^/RES fjavac /'; $BT/d8 --lib $PL --min-api 21 --output . $(find out -name '*.class') 2>&1 | sed 's/^/RES fd8 /'
$BT/aapt2 link -o u.apk -I $PL --manifest AndroidManifest.xml 2>&1 | sed 's/^/RES faapt /'; zip -q u.apk classes.dex; $BT/zipalign -f 4 u.apk a.apk; $BT/apksigner sign --ks ../k --ks-pass pass:android a.apk; adb install -r -g a.apk | sed 's/^/RES install /' )
adb logcat -c; open 1; adb unroot; sleep 4; adb wait-for-device; sleep 6; K KEYCODE_HOME
echo "RES id $(adb shell id | cut -c1-60)"; adb shell getevent -lp | grep -E "add device|name:|MT_POSITION_[XY]|VOLUMEDOWN" | head -3 | sed 's/^/RES ev /'
adb push tap.json /data/local/tmp/ >/dev/null; (adb shell uinput /data/local/tmp/tap.json >/dev/null 2>&1 &); sleep 2; adb shell mkdir -p /data/local/tmp/kishi; adb push kishi-catch.bat /data/local/tmp/kishi/ >/dev/null
adb shell "cd /data/local/tmp/kishi && sed '1,/^:SCRIPT/d' kishi-catch.bat | tr -d '\r' > catch.sh && SHOPT=-x KISHI=virtio MAX=32 sh /data/local/tmp/kishi/catch.sh" | sed 's/^/RES start /'
L(){ adb shell cat /data/local/tmp/kishi/log.txt; }
for w in $(seq 1 60); do L | grep -q "say: Now start" && break; sleep 0.5; done; sleep 1; shot "toast"; sleep 30; shot "thanks"
adb logcat -d -s FakeCortex | head -4 | cut -c1-150 | sed 's/^/RES touch /'
sleep 12; adb shell cmd statusbar expand-notifications; sleep 2; shot "notes"; adb shell cmd statusbar collapse; for w in $(seq 1 12); do sleep 5; L | grep -qE "^[0-9]+ end" && break; done; sleep 2; shot "end"
adb shell ps -ef | grep -E 'shell' | grep -vE 'ps -ef|adbd' | tail -12 | cut -c1-150 | sed 's/^/RES ps /'; adb shell "grep -vE \"typeset 't=| -lt |^\+ :|^\+ now|NOW=\" /data/local/tmp/kishi/log.txt" | grep -A150 'say: Thank' | cut -c1-210 | head -70 | sed 's/^/RES log /'; adb logcat -d | grep -aE 'Killing|lowmemorykiller|Force stopping|force-stop' | tail -8 | cut -c1-180 | sed 's/^/RES kill /'
adb root; sleep 4; adb wait-for-device; adb shell cat /data/data/$PKG/shared_prefs/controller_check.xml | grep -A60 'name="caught"' | sed 's/&#10;/\n/g' | head -4 | cut -c1-150 | sed 's/^/RES t /'
adb logcat -d | grep -aE "FATAL|E AndroidRuntime" | head -20 | cut -c1-200 | sed 's/^/RES log /'
for n in $(seq 1 $T); do convert s$n.png -resize 1000x1000 -quality 70 s$n.jpg; echo "BEGIN i$n"; base64 -w 2000 s$n.jpg; echo END; done
true
