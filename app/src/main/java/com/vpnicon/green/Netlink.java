package com.vpnicon.green;

import java.nio.BufferUnderflowException;
import java.nio.ByteBuffer;
import java.nio.ByteOrder;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/**
 * Builds and reads rtnetlink dumps of routing rules and routes.
 * Has no Android dependency, so that test/run.sh can check it against a real kernel.
 */
final class Netlink {

    static final short RTM_GETROUTE = 26;
    static final short RTM_GETRULE = 34;

    private static final int RTM_NEWROUTE = 24;
    private static final int RTM_NEWRULE = 32;
    private static final int NLMSG_ERROR = 2;
    private static final int NLMSG_DONE = 3;
    private static final int NLM_F_REQUEST = 1;
    private static final int NLM_F_DUMP = 0x300;
    private static final int HEADER = 16;

    static final class Rule {
        int priority;
        int mark;
        long table;
        boolean lookup;
    }

    static final class Route {
        long table;
        boolean local;
        boolean isDefault;
        /** Index of the interface that the packets leave through, or 0. */
        int out;
    }

    /** What one dump holds. */
    static final class Dump {
        final List<Rule> rules = new ArrayList<>();
        final List<Route> routes = new ArrayList<>();
        /** The errno with which the kernel refused, or 0. */
        int error;
        boolean done;
    }

    private Netlink() {}

    static byte[] request(short type, int family) {
        int length = HEADER + 12; // rtmsg and fib_rule_hdr, which both begin with the family
        ByteBuffer b = ByteBuffer.allocate(length).order(ByteOrder.nativeOrder());
        b.putInt(length).putShort(type).putShort((short) (NLM_F_REQUEST | NLM_F_DUMP));
        b.putInt(1).putInt(0).put((byte) family);
        return b.array();
    }

    /** Adds one datagram to the dump. */
    static void read(byte[] data, int length, Dump out) {
        ByteBuffer b = ByteBuffer.wrap(data, 0, length).order(ByteOrder.nativeOrder());
        try {
            int at = 0;
            while (at + HEADER <= length && !out.done) {
                int size = b.getInt(at);
                int type = b.getShort(at + 4) & 0xffff;
                if (size < HEADER || at + size > length) break;
                int body = at + HEADER;
                int end = at + size;
                if (type == NLMSG_DONE) {
                    out.done = true;
                } else if (type == NLMSG_ERROR) {
                    out.error = -b.getInt(body);
                    out.done = true;
                } else if (type == RTM_NEWRULE) {
                    out.rules.add(rule(b, body, end));
                } else if (type == RTM_NEWROUTE) {
                    out.routes.add(route(b, body, end));
                }
                at += align(size);
            }
        } catch (IndexOutOfBoundsException | BufferUnderflowException e) {
            out.done = true;
        }
    }

    private static Rule rule(ByteBuffer b, int body, int end) {
        Rule r = new Rule();
        r.table = b.get(body + 4) & 0xff;
        r.lookup = b.get(body + 7) == 1; // FR_ACT_TO_TBL
        Map<Integer, int[]> a = attributes(b, body + 12, end);
        r.priority = integer(b, a, 6, 0);
        r.mark = integer(b, a, 10, 0);
        r.table = integer(b, a, 15, (int) r.table) & 0xffffffffL;
        return r;
    }

    private static Route route(ByteBuffer b, int body, int end) {
        Route r = new Route();
        r.isDefault = b.get(body + 1) == 0; // length of the destination prefix
        r.local = b.get(body + 7) == 2; // RTN_LOCAL
        r.table = b.get(body + 4) & 0xff;
        Map<Integer, int[]> a = attributes(b, body + 12, end);
        r.out = integer(b, a, 4, 0);
        r.table = integer(b, a, 15, (int) r.table) & 0xffffffffL;
        return r;
    }

    /** Type to position and length of the value. */
    private static Map<Integer, int[]> attributes(ByteBuffer b, int at, int end) {
        Map<Integer, int[]> found = new HashMap<>();
        while (at + 4 <= end) {
            int size = b.getShort(at) & 0xffff;
            if (size < 4 || at + size > end) break;
            found.put(b.getShort(at + 2) & 0x3fff, new int[] {at + 4, size - 4});
            at += align(size);
        }
        return found;
    }

    private static int integer(ByteBuffer b, Map<Integer, int[]> a, int type, int fallback) {
        int[] v = a.get(type);
        return v == null || v[1] < 4 ? fallback : b.getInt(v[0]);
    }

    private static int align(int size) {
        return (size + 3) & ~3;
    }
}
