#!/usr/bin/env bash
# Task 005 B4: observe ALL network traffic of the launcher's UID on the emulator (not only traffic to the local stand-in).
#
#   SERIAL=emulator-5554 tools/net-traffic.sh start      # needs `adb root` (works on the Google APIs emulator image)
#   ... use the launcher ...
#   SERIAL=emulator-5554 tools/net-traffic.sh report     # summary so far, traffic keeps being observed
#   SERIAL=emulator-5554 tools/net-traffic.sh stop       # final summary, then removes the rules and stops the poller
#   SERIAL=emulator-5554 tools/net-traffic.sh mark       # prints the current packet/byte counters (for before/after checks)
#
# Output line:  packets=N bytes=M remotes=[ip:port ...]   (IPv4 and IPv6, loopback and real interfaces; DNS counts as packets)
# How it works (two independent observers, so one cannot hide traffic from the other):
#   1. iptables/ip6tables OUTPUT rules matching `-m owner --uid-owner <uid>` count every packet and byte the UID sends out of
#      any interface, loopback included (the stand-in is reached over `adb reverse tcp:8765 tcp:8765`, as http://127.0.0.1:8765).
#   2. tools/net_traffic_poll.py polls /proc/net/{tcp,tcp6,udp,udp6} a few times a second and records every remote
#      address:port a socket of that UID connects to, with the first time it was seen.
# PASS for "no network requests" means: packets=0 and remotes=[].
set -u
SERIAL=${SERIAL:-emulator-5554}
PKG=${PKG:-dev.cleanroom.launcher}
ADB="adb -s $SERIAL"
DIR=/tmp/net-traffic-$SERIAL
HERE=$(cd "$(dirname "$0")" && pwd)
mkdir -p "$DIR"

uid() { $ADB shell cmd package list packages -U "$PKG" | tr -d '\r' | sed -n 's/.*uid:\([0-9]*\).*/\1/p' | head -1; }
ipt() { $ADB shell "iptables -w $*" 2>&1; }
ip6t() { $ADB shell "ip6tables -w $*" 2>&1; }

counters() { # prints "packets bytes" summed over the counting rules (iptables + ip6tables): loopback AND other interfaces,
  # because the stand-in is reached through `adb reverse` on the loopback (the emulator cannot use 10.0.2.2 behind a proxy)
  local u=$1 p=0 b=0 out
  for t in ipt ip6t; do
    out=$($t -L OUTPUT -v -n -x | tr -d '\r' | grep "owner UID match $u" || true)
    while read -r pk by rest; do [ -n "${pk:-}" ] && p=$((p + pk)) && b=$((b + by)); done <<<"$out"
  done
  echo "$p $b"
}

case "${1:-}" in
start)
  $ADB root >/dev/null 2>&1; $ADB wait-for-device; sleep 2
  U=$(uid); [ -n "$U" ] || { echo "package $PKG not installed" >&2; exit 1; }
  echo "$U" >"$DIR/uid"
  # counting rules (no target: they only count), excluding loopback. (The emulator kernel has no LOG target.)
  for t in ipt ip6t; do
    $t -D OUTPUT -m owner --uid-owner "$U" ! -o lo 2>/dev/null >/dev/null
    $t -I OUTPUT 1 -m owner --uid-owner "$U" ! -o lo | grep -v '^$' || true
    $t -D OUTPUT -m owner --uid-owner "$U" -o lo 2>/dev/null >/dev/null
    $t -I OUTPUT 1 -m owner --uid-owner "$U" -o lo | grep -v '^$' || true
  done
  # the poller (host side, reads the device's /proc/net tables through adb)
  [ -f "$DIR/poll.pid" ] && kill "$(cat "$DIR/poll.pid")" 2>/dev/null
  : >"$DIR/remotes.txt"
  nohup python3 -I "$HERE/net_traffic_poll.py" "$SERIAL" "$U" "$DIR/remotes.txt" >/dev/null 2>&1 &
  echo $! >"$DIR/poll.pid"
  echo "observing uid=$U on $SERIAL"
  ;;
mark)
  U=$(cat "$DIR/uid"); read -r p b <<<"$(counters "$U")"; echo "packets=$p bytes=$b"
  ;;
report|stop)
  U=$(cat "$DIR/uid" 2>/dev/null) || { echo "not started" >&2; exit 1; }
  sleep 1 # let the poller take a last look
  read -r p b <<<"$(counters "$U")"
  remotes=$(cut -d' ' -f2 "$DIR/remotes.txt" | sort -u | tr '\n' ' ')
  echo "packets=$p bytes=$b remotes=[${remotes% }]"
  if [ -s "$DIR/remotes.txt" ]; then echo "first seen:"; sort -u -k2,2 "$DIR/remotes.txt" | sed 's/^/  /'; fi
  if [ "$1" = stop ]; then
    kill "$(cat "$DIR/poll.pid")" 2>/dev/null
    for t in ipt ip6t; do
      $t -D OUTPUT -m owner --uid-owner "$U" ! -o lo >/dev/null 2>&1
      $t -D OUTPUT -m owner --uid-owner "$U" -o lo >/dev/null 2>&1
    done
  fi
  ;;
*) sed -n 2,19p "$0"; exit 2 ;;
esac
