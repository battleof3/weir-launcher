#!/bin/sh
# Sends the debug touch command (TouchDebugReceiver) and prints its answer: tools/touch.sh --es op down --es at 200,600
# WAIT: seconds before the log is read (a movement ends with "moved"). ANDROID_SERIAL chooses the device.
# The arguments go to the device's shell as they are, so a path with spaces needs its own quotes: --es path "'10,20 30,40'"
adb logcat -c
adb shell am broadcast -n dev.cleanroom.launcher/.ui.TouchDebugReceiver -a dev.cleanroom.launcher.DEBUG_TOUCH "$@" >/dev/null
sleep "${WAIT:-0.5}"
adb logcat -d -s WeirTouch:I | sed -n 's/.*WeirTouch: //p'
