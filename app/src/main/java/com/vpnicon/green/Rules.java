package com.vpnicon.green;

import java.util.Locale;

/** Pure decisions shared between the preview and SystemUI. */
final class Rules {
    static final int WIFI = 1, MOBILE = 2, ALL = WIFI | MOBILE;
    static final int GREEN = 0xff4caf50;
    static final Rules DEFAULTS = new Rules(GREEN, GREEN, ALL);

    final int light, dark, enabled;

    Rules(int light, int dark, int enabled) {
        this.light = light | 0xff000000;
        this.dark = dark | 0xff000000;
        this.enabled = enabled & ALL;
    }

    Rules withColor(boolean night, int color) {
        return new Rules(night ? light : color, night ? color : dark, enabled);
    }

    Rules withFlag(int flag, boolean value) {
        return new Rules(light, dark, value ? enabled | flag : enabled & ~flag);
    }

    // A zero result leaves Android's own rendering in control.
    int tint(int icon, int route, boolean night) {
        if ((enabled & icon) == 0 || icon != route) return 0;
        return night ? dark : light;
    }

    boolean same(Rules other) {
        return light == other.light && dark == other.dark && enabled == other.enabled;
    }

    static int parse(String text) {
        String s = text.trim();
        if (!s.matches("#?[a-fA-F0-9]{6}")) throw new IllegalArgumentException();
        return Integer.parseInt(s.substring(s.length() - 6), 16) | 0xff000000;
    }

    static String hex(int color) {
        return String.format(Locale.ROOT, "#%06X", color & 0xffffff);
    }
}
