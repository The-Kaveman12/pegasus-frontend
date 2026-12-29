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
adb logcat -c; open 1; shot "page"
tap 420 100; sleep 2; shot "progress"; for w in $(seq 1 28); do sleep 8; adb shell cat /data/data/$PKG/shared_prefs/controller_check.xml | grep -q "profile in use" && break; done; echo "RES scan took about $((w*8)) s"; sleep 2; shot "scan"; K KEYCODE_BACK; sleep 1
adb shell cat /data/data/$PKG/shared_prefs/controller_check.xml | grep -A60 'name="scan"' | sed 's/&#10;/\n/g' | grep -B60 -m1 '</string>' | cut -c1-180 | sed 's/^/RES t /'
tap 590 100; sleep 2; shot "test"; tap 500 600; sleep 1; tap 700 100; sleep 1; tap 648 500; sleep 2; prefs "move:"; tap 500 600; sleep 2; prefs "end:"
adb shell "pm list packages -U pegasus; logcat -d -v threadtime --uid=$(printf '%s' '$(pm list packages -U pegasus | sed "s/.*uid://" | tr "\n" "," | sed "s/,$//")' | sed 's/"/\\"/g')" > /tmp/l.txt 2>&1; echo "RES bat $(wc -l < /tmp/l.txt) lines"; head -4 /tmp/l.txt | cut -c1-150 | sed 's/^/RES bat /'
cat > /tmp/b.sh <<'EOB'
adb shell "pm list packages -U pegasus; logcat -d -v threadtime --uid=\$(pm list packages -U pegasus | sed 's/.*uid://' | tr '\\n' ',' | sed 's/,\$//')" > /tmp/m.txt 2>&1
EOB
bash /tmp/b.sh; echo "RES same $(wc -l < /tmp/m.txt) lines"; head -5 /tmp/m.txt | cut -c1-150 | sed 's/^/RES same /'
adb logcat -d | grep -aE "FATAL|E AndroidRuntime" | head -20 | cut -c1-200 | sed 's/^/RES log /'
for n in $(seq 1 $T); do convert s$n.png -resize 1000x1000 -quality 70 s$n.jpg; echo "BEGIN i$n"; base64 -w 2000 s$n.jpg; echo END; done
true
