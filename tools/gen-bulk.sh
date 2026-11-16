#!/bin/sh
# Generates samples/src/bulk{1,2,3}/AndroidManifest.xml: 3 packages with 160 launcher aliases each (about 1,100 rows with a
# work profile). Run from the repo root; the output is committed. Install with :samples:assembleBulk{1,2,3}Debug.
for p in 1 2 3; do
  d=samples/src/bulk$p; mkdir -p $d
  {
    echo '<manifest xmlns:android="http://schemas.android.com/apk/res/android">'
    echo '    <application>'
    i=0
    while [ $i -lt 159 ]; do
      n=$(printf '%03d' $i)
      L=$(echo A B C D E F G H I J K L M N O P Q R S T U V W X Y Z | cut -d' ' -f$(( (i * 7 + p) % 26 + 1 )))
      echo "        <activity-alias android:name=\".B$n\" android:targetActivity=\"android.app.Activity\" android:label=\"${L}ulk $p entry $n\" android:icon=\"@drawable/ic\" android:exported=\"true\"><intent-filter><action android:name=\"android.intent.action.MAIN\" /><category android:name=\"android.intent.category.LAUNCHER\" /></intent-filter></activity-alias>"
      i=$((i+1))
    done
    echo '    </application>'
    echo '</manifest>'
  } > $d/AndroidManifest.xml
done
