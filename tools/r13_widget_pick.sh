#!/bin/bash
# usage: pick.sh <y of widget in chooser> <out.png> [heightdp]
export ANDROID_SERIAL=emulator-5556
adb shell am force-stop dev.cleanroom.launcher
adb shell "run-as dev.cleanroom.launcher sed -i -e 's/name=\"top_content\">[a-z]*/name=\"top_content\">nothing/' -e 's/name=\"top_widget_id\" value=\"[0-9-]*\"/name=\"top_widget_id\" value=\"-1\"/' shared_prefs/settings.xml"
adb shell "run-as dev.cleanroom.launcher sed -i 's/name=\"top_height_dp\" value=\"[0-9-]*\"/name=\"top_height_dp\" value=\"${3:--1}\"/' shared_prefs/settings.xml"
adb shell input keyevent HOME; sleep 4.5
adb shell input swipe 980 2230 980 2230 600; sleep 1.5
adb shell input tap 720 2016; sleep 2.5
adb shell input tap 700 2030; sleep 1
adb shell input tap 760 1410; sleep 1.5
adb shell input tap 720 $1; sleep 2.5
adb exec-out screencap -p > ${2%.png}-dialog.png
adb shell input tap 176 1508; sleep 3
adb exec-out screencap -p > ${2%.png}-config.png
