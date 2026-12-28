#!/bin/bash
# monkey.sh [-s serial] [-n events per run] seed...: random input for the launcher only (task 011 B1). Runs with an odd seed start from
# the default state with nine favorites, runs with an even one with everything on. Prints one line per run: events injected, crashes and
# "not responding" of the launcher (from the system's event log; other apps may crash, the emulator's own recents screen does), and whether it still answers. Needs what tools/start_bench.py needs.
S=emulator-5554; N=50000
while [ "${1#-}" != "$1" ]; do [ "$1" = -s ] && S=$2; [ "$1" = -n ] && N=$2; shift 2; done
A="adb -s $S"; P=dev.cleanroom.launcher; H=$(dirname "$0"); total=0; faults=0
for seed in "$@"; do
  what=default; if [ $((seed % 2)) = 0 ]; then what=everything; "$H/state.py" -s $S everything fav=9 dot.swipe_up=flip_light_dark; else "$H/state.py" -s $S fav=9 top_content=clock dot.swipe_up=flip_light_dark; fi
  $A shell "logcat -b all -c; am start -a android.intent.action.MAIN -c android.intent.category.HOME >/dev/null 2>&1; sleep 5"
  t=$(date +%s)
  out=$($A shell "monkey -p $P -c android.intent.category.HOME -c android.intent.category.LAUNCHER -s $seed --pct-syskeys 3 --pct-appswitch 3 --pct-anyevent 2 --ignore-crashes --ignore-timeouts --ignore-security-exceptions -v $N 2>&1 | grep -vE '^ *:?(Sending|Switch|//|Rejecting|Sleeping)' | tail -25")
  n=$(echo "$out" | grep -oE 'Events injected: [0-9]+' | grep -oE '[0-9]+'); total=$((total + ${n:-0}))
  $A shell "logcat -d -b events | grep -E 'am_crash|am_anr' | grep $P" > /tmp/monkey-$seed.txt; f=$(wc -l < /tmp/monkey-$seed.txt); faults=$((faults + f))
  $A shell "logcat -d -b crash" > /tmp/monkey-$seed-crash.txt
  $A shell "cmd statusbar collapse; settings put global animator_duration_scale 1; input keyevent BACK; input keyevent BACK; am start -a android.settings.SETTINGS >/dev/null 2>&1; sleep 1; input keyevent HOME; sleep 2"
  up=$($A shell "dumpsys window displays | grep mCurrentFocus" | grep -c $P)
  echo "seed $seed, $what: ${n:-0} events in $(( $(date +%s) - t )) s, crashes and not-responding $f, Home answers: $([ $up -gt 0 ] && echo yes || echo NO)"
  [ -z "$n" ] || [ "$f" != 0 ] && echo "$out" | tail -8
done
echo "$total events, $faults faults"
