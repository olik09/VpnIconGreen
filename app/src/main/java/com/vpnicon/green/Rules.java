package com.vpnicon.green;

import java.util.Arrays;
import java.util.Locale;

/** The settings, and the decisions shared between the preview and SystemUI. Never changes once made. */
final class Rules {
    static final int WIFI = 1, MOBILE = 2, ALL = WIFI | MOBILE;
    static final int GREEN = 0xff4caf50;
    /** As the second color: fades into whatever color the system gave the icon. */
    static final int ORIGINAL = 0;
    /** As the second color: fades into nothing. */
    static final int TRANSPARENT = 1;
    /** In percent. With more, the icon could not be seen at all. */
    static final int MAX_TRANSPARENCY = 90;

    /** Names of the settings where they are stored or sent, in the order of their values. */
    static final String[] KEYS = {"light", "dark", "enabled", "light2", "dark2", "gradient", "upward", "thickness", "transparency"};
    private static final int LIGHT = 0, DARK = 1, ENABLED = 2, LIGHT2 = 3, DARK2 = 4, GRADIENT = 5, UPWARD = 6, THICKNESS = 7, TRANSPARENCY = 8;
    private static final int[] DEFAULT_VALUES = {GREEN, GREEN, ALL, ORIGINAL, ORIGINAL, 0, 0, 50, 0};
    static final Rules DEFAULTS = new Rules(DEFAULT_VALUES);

    /** How much of the icon the change from one color to the other takes up. */
    private static final float SOFTNESS = 0.6f;

    private final int[] values;

    Rules(int[] values) {
        this.values = values.clone();
    }

    int[] values() {
        return values.clone();
    }

    private Rules with(int index, int value) {
        int[] changed = values.clone();
        changed[index] = value;
        return new Rules(changed);
    }

    Rules withColor(boolean night, int color) {
        return with(night ? DARK : LIGHT, color);
    }

    Rules withSecond(boolean night, int color) {
        return with(night ? DARK2 : LIGHT2, color);
    }

    Rules withFlag(int flag, boolean value) {
        return with(ENABLED, value ? values[ENABLED] | flag : values[ENABLED] & ~flag);
    }

    Rules withGradient(boolean value) {
        return with(GRADIENT, value ? 1 : 0);
    }

    Rules withUpward(boolean value) {
        return with(UPWARD, value ? 1 : 0);
    }

    Rules withThickness(int percent) {
        return with(THICKNESS, percent);
    }

    Rules withTransparency(int percent) {
        return with(TRANSPARENCY, percent);
    }

    int color(boolean night) {
        return values[night ? DARK : LIGHT] | 0xff000000;
    }

    /** ORIGINAL, TRANSPARENT or a color. */
    int second(boolean night) {
        return values[night ? DARK2 : LIGHT2];
    }

    boolean enabled(int icon) {
        return (values[ENABLED] & icon) != 0;
    }

    boolean gradient() {
        return values[GRADIENT] != 0;
    }

    /** From the bottom to the top, rather than from left to right. */
    boolean upward() {
        return values[UPWARD] != 0;
    }

    /** How much of the icon has the first color, in percent. */
    int thickness() {
        return Math.max(0, Math.min(100, values[THICKNESS]));
    }

    int transparency() {
        return Math.max(0, Math.min(MAX_TRANSPARENCY, values[TRANSPARENCY]));
    }

    /** What is left of the color, from 0 to 1. */
    float opacity() {
        return 1 - transparency() / 100f;
    }

    /** Where the first color begins to fade, as a part of the icon. Can lie outside of it. */
    float fadeStart() {
        return thickness() / 100f * (1 + SOFTNESS) - SOFTNESS;
    }

    /** Where only the second color is left. */
    float fadeEnd() {
        return fadeStart() + SOFTNESS;
    }

    // A zero result leaves Android's own rendering in control.
    int tint(int icon, int route, boolean night) {
        return enabled(icon) && icon == route ? color(night) & 0xffffff | Math.round(255 * opacity()) << 24 : 0;
    }

    @Override public boolean equals(Object other) {
        return other instanceof Rules && Arrays.equals(values, ((Rules) other).values);
    }

    @Override public int hashCode() {
        return Arrays.hashCode(values);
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
