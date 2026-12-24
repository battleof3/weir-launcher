#!/bin/bash
# Round 26: does a favorite's preview go blank when a notification is posted just after a work profile was removed (QA r23 p1)?
# Usage: r26_profile_blank.sh <runs>. Needs Pure black, the notifier app as the second favorite, notifications on. Counts the bright pixels
# of the favorites in every recorded frame; "blank" = a frame with no more of them than without any preview, after a preview was shown.
# Removes EVERY other user of the emulator. Recordings stay in /tmp/pb.
export ANDROID_SERIAL=${ANDROID_SERIAL:-emulator-5554}; N="$(dirname "$0")/r8_nc.sh"; P=dev.cleanroom.launcher; O=/tmp/pb; mkdir -p $O
adb shell settings put global hide_error_dialogs 1 # another app's crash dialog dims Home
for r in $(seq "$1"); do
  $N cancelall; for u in $(adb shell pm list users | grep -o '{[0-9]*' | tr -d '{' | grep -v '^0$'); do adb shell pm remove-user "$u" >/dev/null; done
  U=$(adb shell pm create-user --profileOf 0 --managed Work | grep -o '[0-9]*' | tail -1); adb shell am start-user -w "$U" >/dev/null; sleep 2
  [ "$r" -le $((($1 + 1) / 2)) ] && adb shell am force-stop $P
  { adb shell am start -a android.settings.SETTINGS >/dev/null 2>&1; sleep 1; adb shell input keyevent HOME; sleep 3; }
  adb exec-out screencap -p > $O/none$r.png
  $N post 1 Before; sleep 2
  adb shell "screenrecord --bit-rate 8000000 --time-limit 7 /sdcard/p.mp4 & sleep 1.2; (pm remove-user $U >/dev/null &); sleep 0.$((RANDOM % 6 + 1)); am broadcast -a dev.cleanroom.notifier.CMD -n dev.cleanroom.notifier/.CmdReceiver --es cmd post --ei id 1 --es title After --es text Body_After >/dev/null; wait"
  adb pull -q /sdcard/p.mp4 $O/p$r.mp4; adb exec-out screencap -p > $O/end$r.png
  python3 -I - $r $O <<'P'
import sys,subprocess,numpy as np
from PIL import Image
r,o=sys.argv[1:]; X,Y,W,H=300,1000,560,1100
n=int((np.asarray(Image.open(f'{o}/none{r}.png').convert('L').crop((X,Y,X+W,Y+H)))>110).sum())
p=subprocess.run(['ffmpeg','-v','error','-i',f'{o}/p{r}.mp4','-vf',f'crop={W}:{H}:{X}:{Y}','-fps_mode','passthrough','-f','rawvideo','-pix_fmt','gray','-'],capture_output=True)
f=(np.frombuffer(p.stdout,np.uint8).reshape(-1,H,W)>110).sum(axis=(1,2))
hi=int(f[0]); limit=n+(hi-n)*0.25
print(f'run {r}: without preview {n}, with {hi}, lowest {f.min()}, last {f[-1]}, frames {len(f)}:', 'BLANK' if f.min()<limit else 'ok' if f[-1]>limit else 'NO PREVIEW AT THE END')
P
done
