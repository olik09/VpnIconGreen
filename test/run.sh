#!/bin/bash
# Checks the detection against a real kernel, in a network namespace of its own.
# Needs root, JDK, python3 and iproute2.
set -euo pipefail
cd "$(dirname "$0")/.."
unset JAVA_TOOL_OPTIONS _JAVA_OPTIONS
if [ "${1:-}" != inside ]; then exec unshare -n "$0" inside; fi
T=$(mktemp -d); trap 'rm -rf "$T"' EXIT
javac -d "$T/c" app/src/main/java/com/vpnicon/green/{Netlink,RootVpn}.java test/*.java
java -cp "$T/c" com.vpnicon.green.Request >"$T/requests"
failed=0
is() { # name expected
  rm -rf "$T/d"; mkdir "$T/d"
  python3 test/dump.py "$T/requests" "$T/d"
  got=$(java -cp "$T/c" com.vpnicon.green.Check "$T/d")
  if [ "$got" = "$2 read=true" ]; then echo "ok    $1"; else echo "WRONG $1: $got"; failed=1; fi
}
hold() { # interface: attach to it as a VPN program does, without which it does not count as running
  python3 -c "import fcntl,struct,time
f=open('/dev/net/tun','r+b',0); fcntl.ioctl(f,0x400454ca,struct.pack('16sH22x',b'$1',0x1001)); time.sleep(99)" & holder=$!
  sleep 0.5
}
release() { kill $holder; wait $holder 2>/dev/null || true; }
none="proxy=false tunnel= routed=null"
ip link set lo up

# What a phone has anyway: rules with marks from 10000 on, and interfaces that are not VPNs.
ip tuntap add wlan0 mode tap; ip link set wlan0 up; ip addr add 10.9.8.7/24 dev wlan0
ip route add default via 10.9.8.1 table 1021
ip rule add pref 10000 fwmark 0xc0000/0xd0000 lookup 99
ip rule add pref 16000 fwmark 0x10064/0x1ffff lookup 1021
ip rule add pref 31000 fwmark 0x0/0xffff lookup 1021
ip tuntap add v4-rmnet0 mode tun; ip link set v4-rmnet0 up
ip tuntap add ipsec1 mode tap; ip link set ipsec1 up
for i in $(seq 1 120); do ip route add 172.16.$i.0/24 dev wlan0 table 1021; done
is "no VPN" "$none"

ip tuntap add tun0 mode tun; ip addr add 10.3.0.2/32 dev tun0; ip link set tun0 up; hold tun0
is "a root tunnel" "proxy=false tunnel=tun0 routed=null"
release; ip link del tun0
is "the tunnel stopped" "$none"

ip tuntap add anyname mode tun; ip addr add 10.4.0.2/32 dev anyname; ip link set anyname up; hold anyname
is "a tunnel that nothing is sent into" "$none"
ip route add default dev anyname table 300; ip rule add fwmark 0x5000000/0x5000000 table 300 pref 50
is "a root tunnel of any name" "proxy=false tunnel= routed=anyname"
ip rule del pref 50; ip route flush table 300; release; ip link del anyname
is "that tunnel stopped" "$none"

ip route add default dev v4-rmnet0 table 400; ip rule add fwmark 9 table 400 pref 60; hold v4-rmnet0
is "a rule for the mobile network" "$none"
release; ip rule del pref 60; ip route flush table 400

ip route add local default dev lo table 100; ip rule add fwmark 1 table 100
is "a root proxy" "proxy=true tunnel= routed=null"
ip rule del fwmark 1 table 100; ip route flush table 100
is "the proxy stopped" "$none"

ip route add default dev wlan0 table 77; ip rule add fwmark 7 table 77 pref 90
is "a rule that is no VPN" "$none"
ip rule del pref 90

ip tuntap add wg0 mode tun; ip addr add 10.2.0.2/32 dev wg0
is "WireGuard, off" "$none"
ip link set wg0 up; hold wg0
is "WireGuard, on" "proxy=false tunnel=wg0 routed=null"
release
exit $failed
