#!/bin/bash
# usage: nc.sh post id title(no spaces) [channel] | cancel id | cancelall
export ANDROID_SERIAL=${ANDROID_SERIAL:-emulator-5556}
B="adb shell am broadcast -a dev.cleanroom.notifier.CMD -n dev.cleanroom.notifier/.CmdReceiver"
case $1 in
 post) $B --es cmd post --ei id $2 --es title $3 --es text Body_$3 ${4:+--es channel $4} >/dev/null;;
 cancel) $B --es cmd cancel --ei id $2 >/dev/null;;
 cancelall) $B --es cmd cancelall >/dev/null;;
esac
