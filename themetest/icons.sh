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
adb shell mkdir -p /data/local/tmp/kishi; adb push kishi-catch.bat /data/local/tmp/kishi/ >/dev/null
adb shell "cd /data/local/tmp/kishi && sed '1,/^:SCRIPT/d' kishi-catch.bat | tr -d '\r' > catch.sh && KISHI='add device' MAX=32 sh /data/local/tmp/kishi/catch.sh" | sed 's/^/RES start /'
L(){ adb shell cat /data/local/tmp/kishi/log.txt; }
for w in $(seq 1 60); do L | grep -q "say: Now start" && break; sleep 1; done; sleep 9; shot "record"
DEV=$(adb shell getevent -lp | grep -A12 "multi_touch_1\"" -B1 | grep -oE "/dev/input/event[0-9]+" | head -1); echo "RES touch device $DEV"
MAXX=$(adb shell getevent -lp $DEV | grep MT_POSITION_X | grep -oE "max [0-9]+" | grep -oE "[0-9]+")
cat > t.sh <<'EOT'
D=$1; sendevent $D 3 47 0; sendevent $D 3 57 $4; sendevent $D 3 53 $2; sendevent $D 3 54 $3; sendevent $D 1 330 1; sendevent $D 0 0 0; sleep 0.1; sendevent $D 3 57 -1; sendevent $D 1 330 0; sendevent $D 0 0 0
EOT
adb push t.sh /data/local/tmp/t.sh >/dev/null; touch_raw(){ adb shell su 0 sh /data/local/tmp/t.sh $DEV $1 $2 $3 2>&1 | head -2 | sed 's/^/RES se /'; }
touch_raw $((MAXX*3/4)) $((MAXX*3/4)) 11; sleep 2; shot "after 1"; touch_raw $((MAXX/4)) $((MAXX/4)) 12; sleep 3; shot "after 2"
adb logcat -d -s FakeCortex | tail -3 | cut -c1-150 | sed 's/^/RES touch /'
for w in $(seq 1 70); do sleep 5; L | grep -qE "^[0-9]+ end" && break; done; sleep 2; shot "end"
L | cut -c1-170 | sed 's/^/RES log /'
adb root; sleep 4; adb wait-for-device; adb shell cat /data/data/$PKG/shared_prefs/controller_check.xml | grep -A60 'name="caught"' | sed 's/&#10;/\n/g' | head -4 | cut -c1-150 | sed 's/^/RES t /'
adb logcat -d | grep -aE "FATAL|E AndroidRuntime" | head -20 | cut -c1-200 | sed 's/^/RES log /'
for n in $(seq 1 $T); do convert s$n.png -resize 1000x1000 -quality 70 s$n.jpg; echo "BEGIN i$n"; base64 -w 2000 s$n.jpg; echo END; done
true
