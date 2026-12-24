#!/bin/sh
# Sends the debug look command (LookDebugReceiver) and prints its answers: tools/look.sh --es theme paper --es note mixed
# ANDROID_SERIAL chooses the device, as adb itself does.
adb logcat -c
adb shell am broadcast -n dev.cleanroom.launcher/.theme.LookDebugReceiver -a dev.cleanroom.launcher.DEBUG_LOOK "$@" >/dev/null
sleep "${WAIT:-1}"
adb logcat -d -s WeirLook:I | sed -n 's/.*WeirLook: //p'
