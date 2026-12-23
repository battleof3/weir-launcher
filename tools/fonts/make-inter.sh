#!/bin/sh
# Task 008 A1: rebuilds app/src/main/assets/fonts/inter_var.ttf from the Inter release the Maven artifact
# org.webjars.npm:typeface-inter:3.18.1 carries (Inter 3.18, SIL Open Font License 1.1, see inter_LICENSE.txt).
# Needs fontTools (pip "fonttools"). The variable font is cut to the weights the themes use (200-700) and subset to
# Latin, Latin Extended, Greek, Cyrillic, punctuation, currency and arrows; other characters fall back to the platform font.
# Usage: tools/fonts/make-inter.sh /path/to/typeface-inter-3.18.1.jar
set -e
JAR="$1"; OUT="$(cd "$(dirname "$0")/../.." && pwd)/app/src/main/assets/fonts"
TMP=$(mktemp -d)
unzip -q -o "$JAR" "*Inter Variable/Single axis/Inter-roman.ttf" "*LICENSE.txt" -d "$TMP"
SRC=$(find "$TMP" -name Inter-roman.ttf)
python3 -m fontTools.varLib.instancer "$SRC" wght=200:700 -o "$TMP/var.ttf" -q
pyftsubset "$TMP/var.ttf" \
  --unicodes="U+0000-024F,U+0259,U+02B0-02FF,U+0300-036F,U+0370-03FF,U+0400-04FF,U+1E00-1EFF,U+2000-206F,U+20A0-20CF,U+2100-214F,U+2190-21FF,U+2212,U+2215,U+FEFF,U+FFFD" \
  --layout-features="kern,liga,calt,tnum,case,ccmp,locl,mark,mkmk" --output-file="$OUT/inter_var.ttf"
cp "$(find "$TMP" -name LICENSE.txt)" "$OUT/inter_LICENSE.txt"
rm -rf "$TMP"
