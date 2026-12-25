#!/bin/sh
# Sends the debug companion command (CompanionDebugReceiver) and prints its answer: tools/companion.sh --es op state
# WAIT: seconds before the log is read. ANDROID_SERIAL chooses the device.
adb logcat -c
adb shell am broadcast -n dev.cleanroom.launcher/.companion.CompanionDebugReceiver -a dev.cleanroom.launcher.DEBUG_COMPANION "$@" >/dev/null
sleep "${WAIT:-0.5}"
adb logcat -d -s WeirCompanion:I | sed -n 's/.*WeirCompanion: //p'
