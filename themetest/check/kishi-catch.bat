@echo off
rem Finds out what Razer Cortex sends to the Kishi. It starts a script on the
rem phone, which stops and starts Cortex many times. The text of that script is
rem at the end of this file. Nothing is installed.
cd /d "%~dp0"
set "ADB=adb"
if exist "%~dp0adb.exe" set "ADB=%~dp0adb.exe"
if exist "%~dp0platform-tools\adb.exe" set "ADB=%~dp0platform-tools\adb.exe"
"%ADB%" version >nul 2>&1
if errorlevel 1 (
  echo adb was not found. Put this file in the platform-tools folder, next to adb.exe.
  pause
  exit /b 1
)
"%ADB%" start-server >nul 2>&1

:check
"%ADB%" -d shell echo ready >nul 2>&1
if not errorlevel 1 goto ready
echo.
echo The phone is not ready yet. adb says:
"%ADB%" -d get-state
"%ADB%" devices
echo   unauthorized = unlock the phone and choose Allow
echo   nothing in the list = check the cable and that USB debugging is on
echo Press a key to try again, or close this window to stop.
pause >nul
goto check

:ready
echo.
echo   1 = start the script on the phone
echo   2 = save its results to kishi-catch.txt
set "CHOICE="
set /p "CHOICE=Type 1 or 2 and press Enter: "
if "%CHOICE%"=="2" goto save
if not "%CHOICE%"=="1" goto ready
"%ADB%" -d shell mkdir -p /data/local/tmp/kishi
"%ADB%" -d push "%~f0" /data/local/tmp/kishi/kishi-catch.bat
"%ADB%" -d shell "cd /data/local/tmp/kishi && sed '1,/^:SCRIPT/d' kishi-catch.bat | tr -d '\r' > catch.sh && sh /data/local/tmp/kishi/catch.sh"
echo.
echo If it says STARTED: unplug the cable and connect the Kishi.
echo The next steps show up on the phone.
pause
exit /b 0

:save
"%ADB%" -d shell "cd /data/local/tmp/kishi && cat log.txt; echo; echo RESULTS; sort -n results.txt" > "%~dp0kishi-catch.txt" 2>&1
echo Done: kishi-catch.txt is in the same folder as this file.
pause
exit /b 0

:SCRIPT
# Looks for the messages that Razer's app sends to the Kishi. The controller
# keeps the last message that it has answered. This starts the app again and
# again, stops it a little later each time, and lets Pegasus read that message.
# It sends nothing to the controller.
D=${DIR:-/data/local/tmp/kishi}; C=com.razer.bianca; P=org.pegasus_frontend.android
KISHI=${KISHI:-Kishi}; MAX=${MAX:-45}; R=$P/.ControllerCheckActivity\$LastMessageReceiver
RES=$D/results.txt; LOG=$D/log.txt

if [ "$1" != run ]; then
    if [ -f $D/pid ] && kill -0 $(cat $D/pid) 2>/dev/null; then kill -9 -$(cat $D/pid) 2>/dev/null; fi
    rm -f $D/stop $D/pid $RES $LOG $D/taps
    setsid nohup sh $SHOPT $0 run >$LOG 2>&1 </dev/null &
    sleep 2
    if [ -f $D/pid ] && kill -0 $(cat $D/pid); then echo "STARTED"; else echo "NOT STARTED"; cat $LOG; fi
    exit
fi
echo $$ > $D/pid
S0=${EPOCHREALTIME%.*}
now() { typeset t=$EPOCHREALTIME; NOW=$(( (${t%.*} - S0) * 1000 + 10#${t#*.} / 1000 )); }
nap() { typeset f=00$(( $1 % 1000 )); sleep $(( $1 / 1000 )).${f: -3}; }
until_ms() { now; [ $(( $1 - NOW )) -gt 60 ] && nap $(( $1 - NOW - 40 )); while now; [ $NOW -lt $1 ]; do :; done; }
note() { now; echo "$NOW $*"; }
say() { note "say: $1"; cmd notification post -S bigtext -t "Kishi script" kishi "$1" >/dev/null 2>&1; }
last() { cmd activity broadcast -n "$R" ${1:+--es label "$1"} 2>&1 | sed -n 's/.*data="\(.*\)".*/\1/p'; }
top() { dumpsys activity activities 2>/dev/null | grep -m1 -E 'topResumedActivity|mResumedActivity' | sed 's/.* u[0-9]* //; s/\/.*//'; }
attached() { getevent -p 2>/dev/null | grep -q "$KISHI"; }
finish() { cmd activity force-stop $C; say "$1"; kill $VOL 2>/dev/null; rm -f $D/pid; note "end"; kill -9 -$$; }
check_stop() { [ -f $D/stop ] && finish "Stopped. Unplug the Kishi and connect it again before you play."; }
launch() { cmd activity force-stop $C; cmd activity start -n "$MAIN" >/dev/null 2>&1; now; T0=$NOW; }

note "waiting for the controller"
i=0; while ! attached; do sleep 1; i=$((i+1)); [ $i -gt 900 ] && finish "The script stopped, no Kishi was connected."; done
sleep 3
MAIN=$(cmd package resolve-activity --brief -a android.intent.action.MAIN -c android.intent.category.LAUNCHER $C | tail -1)
HOME_APP=$(cmd package resolve-activity --brief -a android.intent.action.MAIN -c android.intent.category.HOME | tail -1); HOME_APP=${HOME_APP%/*}
note "app $MAIN, home $HOME_APP"

i=0; while a=$(last); [ "$a" = "no access" ] || [ "$a" = "no controller" ] || [ -z "$a" ]; do
    [ $((i % 6)) = 0 ] && say "Open Controller check in Pegasus, choose Layout and allow access to the Kishi"
    note "access: $a"; sleep 3; i=$((i+1)); [ $i -gt 200 ] && finish "The script stopped, Pegasus has no access to the Kishi."; done
note "first message: $a"

# The touchscreen of the phone, and the volume button that stops this
eval $(getevent -lp 2>/dev/null | while read -r a b c d; do case "$a $b" in
    "add device") DEV=$d; N=; X=;;
    "name: "*) N="$b $c $d"; case "$N" in *"$KISHI"*) DEV=;; esac;;
    "ABS_MT_POSITION_X :") X=${d#*max }; X=${X%%,*};;
    "ABS_MT_POSITION_Y :") Y=${d#*max }; Y=${Y%%,*}; [ -n "$DEV" ] && [ -n "$X" ] && echo "[ -z \"\$TDEV\" ] && { TDEV=$DEV; MX=$X; MY=$Y; };";;
    esac; case "$a $b $c $d" in *KEY_VOLUMEDOWN*) [ -n "$DEV" ] && echo "VDEV=$DEV;";; esac; done)
note "touchscreen $TDEV $MX $MY, volume button $VDEV"
[ -z "$TDEV" ] && finish "The script stopped, it could not find the touchscreen."
[ -n "$VDEV" ] && { ( while :; do getevent -lqc 1 $VDEV | grep -q KEY_VOLUMEDOWN && touch $D/stop; done ) & VOL=$!; }

# Remember how the game is started
record() {
    x=0; y=0; down=0; was=0
    getevent -l $TDEV | while read -r type code value; do case "$code" in
        ABS_MT_POSITION_X) x=$((16#$value));;
        ABS_MT_POSITION_Y) y=$((16#$value));;
        ABS_MT_TRACKING_ID) [ "$value" = ffffffff ] && down=0 || down=1;;
        SYN_REPORT) if [ $down != $was ]; then now; echo "$down $x $y $NOW" >> $D/taps; was=$down; fi;;
    esac; done
}
say "Now start your game in Cortex. Use your finger, not the Kishi. Just once, the script repeats it."
sleep 4
: > $D/taps
launch; record & REC=$!
i=0; ROT=1; while :; do
    check_stop; t=$(top)
    case "$t" in
        $C) ROT=$(dumpsys window displays 2>/dev/null | grep -m1 -oE 'mCurrentRotation=[A-Z_]*[0-9]+' | grep -oE '[0-9]+$'); case "$ROT" in 90) ROT=1;; 180) ROT=2;; 270) ROT=3;; esac;;
        ""|$HOME_APP|$P|android|com.android.systemui|*permissioncontroller*|*packageinstaller*|com.google.android.googlequicksearchbox) ;;
        *) break;;
    esac
    i=$((i+1)); [ $i -gt 600 ] && finish "The script stopped, no game was started."
    sleep 0.2
done
now; GAME=$(( NOW - T0 )); GAMEAPP=$t
pkill -P $REC 2>/dev/null; kill $REC 2>/dev/null
SIZE=$(wm size | tail -1); SIZE=${SIZE##* }; W=${SIZE%x*}; H=${SIZE#*x}
note "game $GAMEAPP after $GAME ms, rotation $ROT, size $W x $H"
# Portrait touches to places on the turned screen
place() { typeset px=$(( $1 * W / (MX + 1) )) py=$(( $2 * H / (MY + 1) )); case "$ROT" in
    1) PX=$py; PY=$((W - 1 - px));; 3) PX=$((H - 1 - py)); PY=$px;; 2) PX=$((W - 1 - px)); PY=$((H - 1 - py));; *) PX=$px; PY=$py;; esac; }
n=0; while read -r down x y t; do
    t=$((t - T0)); [ $t -gt $GAME ] && break
    if [ $down = 1 ]; then place $x $y; ax=$PX; ay=$PY; at=$t
    elif [ -n "$at" ]; then place $x $y; TAP[n]="$ax $ay $PX $PY $((t - at))"; WHEN[n]=$at; LAST=$t; n=$((n+1)); at=; fi
done < $D/taps
i=0; while [ $i -lt $n ]; do note "tap ${WHEN[i]}: ${TAP[i]}"; i=$((i+1)); done
[ $n = 0 ] && finish "The script stopped, it saw no touches. Start it again and use your finger in Cortex."

# Stops by itself when the round is over: this shell ends if it waits for a
# job that was killed
over() { typeset c=; read -r c < $D/round; [ "$c" != "$1" ]; }
replay() { typeset i=0; while [ $i -lt $n ]; do
    until_ms $((T0 + WHEN[i] - 350))
    over $1 && return
    # never tap on something else
    if [ "$(top)" != $C ]; then echo "other app before tap $i" > $D/wrong; return; fi
    until_ms $((T0 + WHEN[i])); over $1 && return; input swipe ${TAP[i]}; i=$((i+1)); done; }

COUNT=0; BAD=0
round() { # $1 = when to stop Cortex, in ms after the last touch
    check_stop; attached || finish "The script stopped, the Kishi was disconnected."
    COUNT=$((COUNT+1)); echo $COUNT > $D/round; rm -f $D/wrong
    cmd activity force-stop $C; input keyevent KEYCODE_HOME; sleep 1
    launch; replay $COUNT &
    until_ms $((T0 + LAST + $1)); typeset at=$((NOW - T0 - LAST))
    cmd activity force-stop $C; echo 0 > $D/round; now; typeset took=$((NOW - T0 - LAST - at))
    typeset m=$(last "$COUNT at $at")
    if [ -f $D/wrong ]; then BAD=$((BAD+1)); note "round $COUNT: $(cat $D/wrong)"; [ $BAD -ge 3 ] && finish "The script stopped, Cortex did not look the same as the first time."; return; fi
    BAD=0; note "round $COUNT at $at, stopping took $took: $m"
    case "$m" in [0-9a-f][0-9a-f][0-9a-f][0-9a-f]*) echo "$at $m" >> $RES;; esac
    [ $((COUNT % 5)) = 0 ] && say "Round $COUNT of at most $MAX. Leave the phone alone. Volume down stops."
}

say "Thank you. Now leave the phone alone, this takes about $(( MAX * (LAST / 1000 + 5) / 60 + 1 )) minutes. Volume down stops."
: > $RES
FROM=-1500; [ $LAST -lt 2500 ] && FROM=0
TO=$((GAME - LAST + 1500)); STEP=$(( (TO - FROM) / 11 ))
i=0; while [ $i -lt 12 ]; do round $((FROM + i * STEP)); i=$((i+1)); done

# Then look between two moments with different messages, first next to those
# that write settings (group 02, below 80)
while [ $COUNT -lt $MAX ]; do
    sort -n $RES > $D/sorted; best=0; pa=; pm=
    while read -r a m; do
        if [ -n "$pa" ] && [ "$m" != "$pm" ]; then
            gap=$((a - pa)); score=$gap
            for q in "$m" "$pm"; do case "$q" in ????????????02[0-7]*) score=$((gap * 20));; esac; done
            [ $gap -ge 6 ] && [ $score -gt $best ] && { best=$score; mid=$((pa + gap / 2)); }
        fi
        pa=$a; pm=$m
    done < $D/sorted
    [ $best = 0 ] && break
    round $mid
done
finish "Finished. In Pegasus, open Controller check and choose Copy. Then unplug the Kishi and connect it again."
