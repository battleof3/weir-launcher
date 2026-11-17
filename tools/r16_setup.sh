#!/bin/bash
# Round 16 lab script: tools/r16_setup.sh <favourites> <top_content> <size_step 0-4> <weather 0|1> [top_height_dp|auto] [extra prefs xml]
# Like r14_setup.sh, plus size step and weather (place Berlin) for the stand-in (tools/weather-standin.py on port 8765).
export ANDROID_SERIAL=${SER:-emulator-5554}
NF=${1:-3}; TC=${2:-clock}; SZ=${3:-2}; WX=${4:-0}; TH=${5:-auto}
adb shell am force-stop dev.cleanroom.launcher
sql="delete from favourites;"; i=0
for p in $(adb shell pm list packages dev.cleanroom.sample | sed 's/package://' | tr -d '\r' | sort | head -$NF); do
  sql="$sql insert into favourites values($i,'$p/android.app.Activity',0,'$p',NULL);"; i=$((i+1)); done
adb shell "run-as dev.cleanroom.launcher sqlite3 databases/launcher.db \"$sql\""
X="<?xml version='1.0' encoding='utf-8' standalone='yes' ?><map><boolean name=\"home_prompt_shown\" value=\"true\" /><boolean name=\"notifications_hint_done\" value=\"true\" /><string name=\"top_content\">$TC</string><int name=\"size_step\" value=\"$SZ\" />"
[ "$TH" != auto ] && X="$X<int name=\"top_height_dp\" value=\"$TH\" />"
[ "$WX" = 1 ] && X="$X<boolean name=\"weather_on\" value=\"true\" /><string name=\"weather_place\">52.5244;13.4105;Berlin</string>"
X="$X$6</map>"
adb shell "run-as dev.cleanroom.launcher sh -c 'rm -f shared_prefs/settings.xml.bak files/weather.json; cat > shared_prefs/settings.xml'" <<< "$X"
adb shell am start -a android.intent.action.MAIN -c android.intent.category.HOME >/dev/null
sleep ${SETTLE:-5}
