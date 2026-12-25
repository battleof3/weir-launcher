#!/bin/bash
# Signs a release APK for measuring (task 011 C4): tools/sign-measure.sh in.apk out.apk
# The key is made on this machine in ~/.weir-measure-key and is not the development key. Never publish an APK signed with it.
# KEYSTORE, KEYALIAS and KEYWORDFILE sign with another key, e.g. to install over an older build.
set -e
dir=$HOME/.weir-measure-key; store=${KEYSTORE:-$dir/measure.keystore}; alias=${KEYALIAS:-measure}; word=${KEYWORDFILE:-$dir/measure.password}
if [ ! -f "$store" ]; then
  umask 077; mkdir -p "$dir"; head -c 18 /dev/urandom | od -An -tx1 | tr -d ' \n' > "$word"
  keytool -genkeypair -keystore "$store" -storetype PKCS12 -alias "$alias" -keyalg RSA -keysize 2048 -validity 14600 -dname "CN=Weir measurements" \
    -storepass:file "$word" -keypass:file "$word" 2>/dev/null
fi
bt=$(ls -d "${ANDROID_HOME:-/opt/android-sdk}"/build-tools/* | sort -V | tail -1)
"$bt/zipalign" -f -p 4 "$1" "$2.aligned"
"$bt/apksigner" sign --ks "$store" --ks-key-alias "$alias" --ks-pass "file:$word" --out "$2" "$2.aligned" 2> >(grep -v "^Picked up" >&2)
rm -f "$2.aligned" "$2.idsig"
