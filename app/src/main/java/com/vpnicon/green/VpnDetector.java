package com.vpnicon.green;

import android.net.ConnectivityManager;
import android.net.Network;
import android.net.NetworkCapabilities;
import android.system.ErrnoException;
import android.system.Os;
import android.system.OsConstants;
import android.system.StructPollfd;

import java.io.FileDescriptor;
import java.net.NetworkInterface;
import java.util.Collections;
import java.util.List;
import java.util.Set;

/** Finds out whether a VPN is on, be it Android's own kind or one that a root app set up. */
final class VpnDetector {

    private static final int AF_NETLINK = 16;
    private static final int NETLINK_ROUTE = 0;
    private static final int TIMEOUT_MS = 1000;

    private final ConnectivityManager connectivity;
    /** What could not be read, for the log. */
    private String problem = "";

    VpnDetector(ConnectivityManager connectivity) {
        this.connectivity = connectivity;
    }

    /** What makes the VPN known, or null without a VPN. Must not run on the main thread. */
    String find() {
        problem = "";
        if (hasAndroidVpn()) return "Android VPN";
        String name = tunnelInterface();
        return name != null ? "interface " + name : rootRouting();
    }

    String problem() {
        return problem;
    }

    private boolean hasAndroidVpn() {
        try {
            for (Network n : connectivity.getAllNetworks()) {
                NetworkCapabilities c = connectivity.getNetworkCapabilities(n);
                if (c != null && c.hasTransport(NetworkCapabilities.TRANSPORT_VPN)) return true;
            }
        } catch (RuntimeException e) {
            failed("networks", e);
        }
        return false;
    }

    private String tunnelInterface() {
        try {
            for (NetworkInterface i : Collections.list(NetworkInterface.getNetworkInterfaces())) {
                if (RootVpn.isTunnel(i.getName()) && i.isUp()) return i.getName();
            }
        } catch (Exception e) {
            failed("interfaces", e);
        }
        return null;
    }

    private String rootRouting() {
        try {
            Netlink.Dump rules = dump(Netlink.RTM_GETRULE, OsConstants.AF_INET);
            Set<Long> tables = RootVpn.divertedTables(rules.rules);
            if (tables.isEmpty()) return null;
            List<Netlink.Route> routes = dump(Netlink.RTM_GETROUTE, OsConstants.AF_INET).routes;
            if (RootVpn.isProxied(tables, routes)) return "root proxy";
            String name = RootVpn.tunnelOf(tables, routes, Collections.list(NetworkInterface.getNetworkInterfaces()));
            if (name != null) return "root tunnel " + name;
        } catch (Exception e) {
            failed("routing rules", e);
        }
        return null;
    }

    private static Netlink.Dump dump(short type, int family) throws Exception {
        FileDescriptor fd = Os.socket(AF_NETLINK, OsConstants.SOCK_RAW | OsConstants.SOCK_CLOEXEC, NETLINK_ROUTE);
        try {
            // Without an address, the kernel itself is the receiver.
            byte[] request = Netlink.request(type, family);
            Os.write(fd, request, 0, request.length);
            StructPollfd poll = new StructPollfd();
            poll.fd = fd;
            poll.events = (short) OsConstants.POLLIN;
            Netlink.Dump dump = new Netlink.Dump();
            byte[] buffer = new byte[65536];
            while (!dump.done) {
                if (Os.poll(new StructPollfd[] {poll}, TIMEOUT_MS) == 0) throw new ErrnoException("netlink", OsConstants.ETIMEDOUT);
                int n = Os.read(fd, buffer, 0, buffer.length);
                if (n <= 0) break;
                Netlink.read(buffer, n, dump);
            }
            if (dump.error != 0) throw new ErrnoException("netlink", dump.error);
            return dump;
        } finally {
            Os.close(fd);
        }
    }

    private void failed(String what, Exception e) {
        problem += " [cannot read " + what + ": " + e.getMessage() + "]";
    }
}
