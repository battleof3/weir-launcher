#!/bin/sh
# Task 008 A5 and A6, answer 011 §6: rebuilds the bundled DM Sans (Wallpaper tint) and Atkinson Hyperlegible (Paper) under
# app/src/main/assets/fonts from the upstream files handed over in handoff/assets/fonts (SIL Open Font License 1.1).
# Every source file is checked against the SHA-256 in the folder's MANIFEST.md first; a mismatch stops the script.
# Needs fontTools (pip "fonttools"). DM Sans is cut to the weights the theme uses (300-700) at optical size 14 (drawn
# for text sizes); both fonts are subset to the same characters as Inter, other characters fall back to the platform font.
# Usage: tools/fonts/make-theme-fonts.sh /path/to/handoff/assets/fonts
set -e
SRC="$1"; OUT="$(cd "$(dirname "$0")/../.." && pwd)/app/src/main/assets/fonts"
[ -f "$SRC/MANIFEST.md" ] || { echo "no MANIFEST.md in '$SRC'" >&2; exit 1; }
export SOURCE_DATE_EPOCH=0 # the same input gives the same bytes
TMP=$(mktemp -d); trap 'rm -rf "$TMP"' EXIT

for f in "dm-sans/DMSans[opsz,wght].ttf" dm-sans/OFL.txt atkinson-hyperlegible/AtkinsonHyperlegible-Regular.ttf \
         atkinson-hyperlegible/AtkinsonHyperlegible-Bold.ttf atkinson-hyperlegible/OFL.txt; do
  want=$(awk -F'|' -v f="$f" '{ n = $2; gsub(/^ +| +$/, "", n) } n == f { s = $4; gsub(/ /, "", s); print s }' "$SRC/MANIFEST.md")
  have=$(sha256sum < "$SRC/$f" | cut -d' ' -f1)
  [ -n "$want" ] && [ "$want" = "$have" ] || { echo "SHA-256 mismatch: $f ($have, manifest: ${want:-none})" >&2; exit 1; }
  echo "ok $have $f"
done

subset() { # in, out
  pyftsubset "$1" \
    --unicodes="U+0000-024F,U+0259,U+02B0-02FF,U+0300-036F,U+0370-03FF,U+0400-04FF,U+1E00-1EFF,U+2000-206F,U+20A0-20CF,U+2100-214F,U+2190-21FF,U+2212,U+2215,U+FEFF,U+FFFD" \
    --layout-features="kern,liga,calt,tnum,case,ccmp,locl,mark,mkmk" --output-file="$2"
}
python3 -m fontTools.varLib.instancer "$SRC/dm-sans/DMSans[opsz,wght].ttf" opsz=14 wght=300:700 -o "$TMP/dm.ttf" -q
subset "$TMP/dm.ttf" "$OUT/dm_sans_var.ttf"
subset "$SRC/atkinson-hyperlegible/AtkinsonHyperlegible-Regular.ttf" "$OUT/atkinson_regular.ttf"
subset "$SRC/atkinson-hyperlegible/AtkinsonHyperlegible-Bold.ttf" "$OUT/atkinson_bold.ttf"
cp "$SRC/dm-sans/OFL.txt" "$OUT/dm_sans_OFL.txt"
cp "$SRC/atkinson-hyperlegible/OFL.txt" "$OUT/atkinson_OFL.txt"
