#!/bin/bash
# Round 24: runs shell commands while no launcher process exists, then prints the package record (answer 012). Debug build only.
# Usage: r24_while_down.sh <package> "pm install-existing --user 10 <package>" [more commands]; another home app must be installed.
export ANDROID_SERIAL=${ANDROID_SERIAL:-emulator-5554}
P=$1; shift; L=dev.cleanroom.launcher; LC=$L/$L.notif.LauncherNotificationListener
rec(){ adb shell "run-as $L cat files/profile-packages.tsv" | grep "|$P	"; }
b=$(rec)
adb shell cmd notification disallow_listener $LC; adb shell cmd package set-home-activity ${OTHER_HOME:?set OTHER_HOME to package/activity of another home app} >/dev/null
adb shell input keyevent HOME; sleep 1; adb shell am force-stop $L; sleep 1
p1=$(adb shell pidof $L); for c in "$@"; do adb shell "$c" >/dev/null; done; sleep 2; p2=$(adb shell pidof $L)
adb shell cmd package set-home-activity $L/.HomeActivity >/dev/null; adb shell cmd notification allow_listener $LC
adb shell input keyevent HOME; sleep 4
a=$(rec); now=$(adb shell date +%s | tr -d '\r')
echo "$P [$*] pid before/after op: '$p1'/'$p2' record: '$b' -> '$a' now=$now"
