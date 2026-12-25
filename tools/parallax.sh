#!/bin/sh
# Sends the debug parallax command (ParallaxDebugReceiver) and prints its answer: tools/parallax.sh --es op hold --ef p 1
# WAIT: seconds before the log is read. ANDROID_SERIAL chooses the device.
adb logcat -c
adb shell am broadcast -n dev.cleanroom.launcher/.motion.ParallaxDebugReceiver -a dev.cleanroom.launcher.DEBUG_PARALLAX "$@" >/dev/null
sleep "${WAIT:-0.7}"
adb logcat -d -s WeirParallax:I | sed -n 's/.*WeirParallax: //p'
