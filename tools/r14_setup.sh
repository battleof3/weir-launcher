#!/bin/bash
# Round 14 lab script: tools/r14_setup.sh <favourites> [top_content=nothing|clock|widget] [top_height_dp=auto] [SER=emulator-5554]
# Seeds N sample apps as favourites, writes the prefs (first-run prompt and notification hint done; top area as given), starts Home.
export ANDROID_SERIAL=${SER:-emulator-5554}
NF=${1:-3}; TC=${2:-nothing}; TH=${3:-auto}
adb shell am force-stop dev.cleanroom.launcher
sql="delete from favourites;"; i=0
for p in $(adb shell pm list packages dev.cleanroom.sample | sed 's/package://' | tr -d '\r' | sort | head -$NF); do
  sql="$sql insert into favourites values($i,'$p/android.app.Activity',0,'$p',NULL);"; i=$((i+1)); done
adb shell "run-as dev.cleanroom.launcher sqlite3 databases/launcher.db \"$sql\""
X="<?xml version='1.0' encoding='utf-8' standalone='yes' ?><map><boolean name=\"home_prompt_shown\" value=\"true\" /><boolean name=\"notifications_hint_done\" value=\"true\" /><string name=\"top_content\">$TC</string>"
[ "$TH" != auto ] && X="$X<int name=\"top_height_dp\" value=\"$TH\" />"
X="$X</map>"
adb shell "run-as dev.cleanroom.launcher sh -c 'rm -f shared_prefs/settings.xml.bak; cat > shared_prefs/settings.xml'" <<< "$X"
adb shell am start -a android.intent.action.MAIN -c android.intent.category.HOME >/dev/null
sleep ${SETTLE:-4}
