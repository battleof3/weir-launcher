#!/bin/bash
# Round 12 test setup: favourites Notifier, Twin Alpha, Twin Beta + 2 samples, notifications on, animations on. Usage: r12_setup.sh [serial]
export ANDROID_SERIAL=${1:-${ANDROID_SERIAL:-emulator-5554}}
adb shell am force-stop dev.cleanroom.launcher
sql="delete from favourites; insert into favourites values(0,'dev.cleanroom.notifier/dev.cleanroom.notifier.MainActivity',0,'dev.cleanroom.notifier',NULL);"
sql="$sql insert into favourites values(1,'dev.cleanroom.notifier/dev.cleanroom.notifier.TwinAlpha',0,'dev.cleanroom.notifier',NULL);"
sql="$sql insert into favourites values(2,'dev.cleanroom.notifier/dev.cleanroom.notifier.TwinBeta',0,'dev.cleanroom.notifier',NULL);"
i=3; for p in $(adb shell pm list packages dev.cleanroom.sample | sed 's/package://' | tr -d '\r' | sort | head -2); do
  sql="$sql insert into favourites values($i,'$p/android.app.Activity',0,'$p',NULL);"; i=$((i+1)); done
adb shell "run-as dev.cleanroom.launcher sqlite3 databases/launcher.db \"$sql\""
adb shell "run-as dev.cleanroom.launcher sed -i 's/name=\"notifications_on\" value=\"false\"/name=\"notifications_on\" value=\"true\"/' shared_prefs/settings.xml"
for k in window_animation_scale transition_animation_scale animator_duration_scale; do adb shell settings put global $k ${ANIM:-1}; done
