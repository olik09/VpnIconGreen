package com.vpnicon.green;

import java.net.NetworkInterface;
import java.net.SocketException;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.regex.Pattern;

/**
 * Recognises VPNs that root apps set up behind Android's back.
 * Has no Android dependency, so that test/run.sh can check it against a real kernel.
 */
final class RootVpn {

    /** Android's own rules begin here. Root apps have to come before them to have an effect. */
    private static final int ANDROID_RULES = 10000;

    /**
     * Names that only VPNs use. Not among them, as Android has these without any VPN: ipsec (Wi-Fi
     * calling), v4-... (IPv6-only mobile networks), tunl0, ip6tnl0 and sit0 (always there).
     */
    private static final Pattern TUNNEL =
        Pattern.compile("(tun|tap|utun|ppp|wg|awg)\\d+|tailscale\\d+|zt[a-z0-9]{8,}|Meta|Mihomo|sing-?box\\d*");

    /** Mobile networks, which can look like tunnels. */
    private static final Pattern MOBILE = Pattern.compile("(v4-|r_?rmnet|rmnet|ccmni|seth|pdp).*");

    private RootVpn() {}

    static boolean isTunnel(String name) {
        return TUNNEL.matcher(name).matches();
    }

    /** Tables that marked packets are sent to ahead of Android's own rules. */
    static Set<Long> divertedTables(List<Netlink.Rule> rules) {
        Set<Long> tables = new HashSet<>();
        for (Netlink.Rule r : rules) {
            if (r.lookup && r.mark != 0 && r.priority < ANDROID_RULES) tables.add(r.table);
        }
        return tables;
    }

    /**
     * Whether one of the tables hands all packets to this phone itself. That is how TPROXY works,
     * which root proxies use instead of an interface, and nothing else does it.
     */
    static boolean isProxied(Set<Long> tables, List<Netlink.Route> routes) {
        for (Netlink.Route r : routes) {
            if (r.local && r.isDefault && tables.contains(r.table)) return true;
        }
        return false;
    }

    /** The running tunnel that one of the tables sends all packets into, whatever its name, or null. */
    static String tunnelOf(Set<Long> tables, List<Netlink.Route> routes, List<NetworkInterface> interfaces) throws SocketException {
        for (Netlink.Route r : routes) {
            if (!r.isDefault || r.out == 0 || !tables.contains(r.table)) continue;
            for (NetworkInterface i : interfaces) {
                if (i.getIndex() == r.out && i.isPointToPoint() && i.isUp() && !MOBILE.matcher(i.getName()).matches()) return i.getName();
            }
        }
        return null;
    }
}
