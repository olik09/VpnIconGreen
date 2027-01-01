package com.vpnicon.green;

import java.net.NetworkInterface;
import java.nio.file.Files;
import java.nio.file.Paths;
import java.util.Collections;
import java.util.Set;

/** Prints what the module would recognise in the dumps that test/dump.py took from the kernel. */
public class Check {
    public static void main(String[] args) throws Exception {
        Netlink.Dump rules = read(args[0], "rules"), routes = read(args[0], "routes");
        Set<Long> tables = RootVpn.divertedTables(rules.rules);
        String tunnel = "";
        for (NetworkInterface i : Collections.list(NetworkInterface.getNetworkInterfaces())) {
            if (RootVpn.isTunnel(i.getName()) && i.isUp()) tunnel = i.getName();
        }
        System.out.println("proxy=" + RootVpn.isProxied(tables, routes.routes)
            + " tunnel=" + tunnel
            + " routed=" + RootVpn.tunnelOf(tables, routes.routes, Collections.list(NetworkInterface.getNetworkInterfaces()))
            + " read=" + (rules.done && routes.done && rules.rules.size() > 2));
    }

    private static Netlink.Dump read(String dir, String name) throws Exception {
        Netlink.Dump dump = new Netlink.Dump();
        for (int i = 0; Files.exists(Paths.get(dir, name + i)); i++) {
            byte[] b = Files.readAllBytes(Paths.get(dir, name + i));
            Netlink.read(b, b.length, dump);
        }
        return dump;
    }
}
