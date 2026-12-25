#!/bin/bash
# security_check.sh [serial]: what another app without permissions can do to the launcher (task 011 C2, T14, T14a). The tries are made
# by the a11yprobe helper app (IntruderActivity); install it and the launcher first. Run it with a debug and a release build.
S=${1:-emulator-5554}; A="adb -s $S"; P=dev.cleanroom.launcher; O=dev.cleanroom.a11yprobe
top() { $A shell "dumpsys activity activities | grep -m1 topResumedActivity" 2>/dev/null | grep -oE '[a-z0-9.]+/[.A-Za-z]+' | head -1; }
prefs() { $A shell "cat /data/data/$P/shared_prefs/settings.xml | md5sum" | tr -d '\r'; }
$A shell "logcat -b all -c; am start -a android.intent.action.MAIN -c android.intent.category.HOME >/dev/null 2>&1; sleep 7"
p0=$($A shell pidof $P); s0=$(prefs)
echo "== closed components"
$A shell "am start -S -n $O/.IntruderActivity >/dev/null; sleep 4; logcat -d -s INTRUDER:I -v raw; echo in front:"; top
echo "== broadcasts the system kept from the launcher"
$A shell "logcat -d | grep -E 'Permission Denial: (receiving|broadcasting)|Exported Denial' | grep $P" | grep -oE "(receiving|broadcasting) Intent \{ act=[^ ]*|Exported Denial.*act=[^ ]*" | sort | uniq -c
echo "== Home"
$A shell "logcat -c; am start -a android.intent.action.MAIN -c android.intent.category.HOME >/dev/null 2>&1; sleep 1; am start -S -n $O/.IntruderActivity --ez home true >/dev/null; sleep 11; logcat -d -s INTRUDER:I -v raw; echo in front:"; top
echo "same process: $([ "$($A shell pidof $P)" = "$p0" ] && echo yes || echo NO), settings unchanged: $([ "$(prefs)" = "$s0" ] && echo yes || echo NO), crashes: $($A shell "logcat -d -b crash | grep -c $P")"
