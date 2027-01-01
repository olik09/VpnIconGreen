package com.vpnicon.green;

/** Writes the two requests in hexadecimal, for test/dump.py to send. */
public class Request {
    public static void main(String[] args) {
        print("rules", Netlink.request(Netlink.RTM_GETRULE, 2));
        print("routes", Netlink.request(Netlink.RTM_GETROUTE, 2));
    }

    private static void print(String name, byte[] data) {
        StringBuilder b = new StringBuilder(name).append(' ');
        for (byte x : data) b.append(String.format("%02x", x));
        System.out.println(b);
    }
}
