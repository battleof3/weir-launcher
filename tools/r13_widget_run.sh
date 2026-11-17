#!/bin/bash
# usage: widget_run.sh <outdir> <n> [heightdp or auto]   one full choose-Digital-widget flow per run; prints bright-pixel count in the top area
export ANDROID_SERIAL=${ANDROID_SERIAL:-emulator-5556}
OUT=$1; N=$2; H=${3:-auto}; mkdir -p $OUT
for r in $(seq 1 $N); do
  adb shell am force-stop dev.cleanroom.launcher
  adb shell "run-as dev.cleanroom.launcher sed -i -e 's/name=\"top_content\">[a-z]*/name=\"top_content\">nothing/' -e 's/name=\"top_widget_id\" value=\"[0-9-]*\"/name=\"top_widget_id\" value=\"-1\"/' shared_prefs/settings.xml"
  if [ "$H" = auto ]; then adb shell "run-as dev.cleanroom.launcher sed -i 's/name=\"top_height_dp\" value=\"[0-9-]*\"/name=\"top_height_dp\" value=\"-1\"/' shared_prefs/settings.xml"
  else adb shell "run-as dev.cleanroom.launcher sed -i 's/name=\"top_height_dp\" value=\"[0-9-]*\"/name=\"top_height_dp\" value=\"$H\"/' shared_prefs/settings.xml"; fi
  adb shell input keyevent HOME; sleep 4.5
  adb shell input swipe 980 2230 980 2230 600; sleep 1.5
  adb shell input tap 720 2016; sleep 2.5       # launcher settings
  adb shell input tap 700 2030; sleep 1         # Top area
  adb shell input tap 760 1410; sleep 1.5       # Widget radio
  adb shell input tap 720 1494; sleep 2.5       # Digital
  adb shell input tap 176 1508; sleep 3         # Create
  adb shell input tap 540 960; sleep 1.5        # style
  PREF=$(adb shell run-as dev.cleanroom.launcher cat shared_prefs/settings.xml | grep -o 'top_content">[a-z]*' | tr -d '\r')
  adb logcat -c
  adb shell input keyevent HOME; sleep 3.5
  adb exec-out screencap -p > $OUT/run$r.png
  python3 -I - $OUT/run$r.png <<'P'
import sys
from PIL import Image
im=Image.open(sys.argv[1]).convert('RGB')
n=sum(1 for x in range(300,700,2) for y in range(80,300,2) if sum(im.getpixel((x,y)))>600)
print(sys.argv[1].split('/')[-1],'bright',n,'WIDGET' if n>200 else 'EMPTY')
P
  echo "   pref: $PREF"
  if [ "$PREF" = 'top_content">widget' ] && grep -q "EMPTY" <(python3 -I -c "
import sys
from PIL import Image
im=Image.open('$OUT/run$r.png').convert('RGB')
print('EMPTY' if sum(1 for x in range(300,700,2) for y in range(80,300,2) if sum(im.getpixel((x,y)))>600)<=200 else 'ok')"); then
    adb logcat -d | grep -i "widgetSize\|AppWidget\|TopArea" | tail -20 > $OUT/empty$r.log
    adb shell dumpsys activity top | grep -A3 "AppWidgetHostView" | head -8 >> $OUT/empty$r.log
    echo "   ^^ EMPTY with widget chosen; evidence $OUT/empty$r.log"
  fi

done
