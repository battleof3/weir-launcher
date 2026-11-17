#!/bin/bash
# Round 13 lab script (needs the emulator-5554 setup from docs/history/worker-notes/r13-list.md; zsh does not word-split $cfg: call with ${=cfg} or from bash).
# setp.sh k=v ... : stops the launcher, writes boolean prefs, starts Home
export ANDROID_SERIAL=${SER:-emulator-5554}
X="<?xml version='1.0' encoding='utf-8' standalone='yes' ?><map><boolean name=\"home_prompt_shown\" value=\"true\" />"
for kv in "$@"; do X="$X<boolean name=\"${kv%%=*}\" value=\"${kv##*=}\" />"; done
X="$X</map>"
adb shell am force-stop dev.cleanroom.launcher
adb shell "run-as dev.cleanroom.launcher sh -c 'rm -f shared_prefs/settings.xml.bak; cat > shared_prefs/settings.xml'" <<< "$X"
sleep ${SETTLE:-5}
