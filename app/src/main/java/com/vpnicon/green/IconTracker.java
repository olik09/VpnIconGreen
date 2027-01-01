package com.vpnicon.green;

import android.content.res.Configuration;
import android.graphics.Paint;
import android.graphics.PorterDuff;
import android.graphics.PorterDuffColorFilter;
import android.view.View;
import android.widget.ImageView;

import java.util.HashMap;
import java.util.LinkedHashSet;
import java.util.Map;
import java.util.Set;
import java.util.WeakHashMap;

/** Finds the signal icons and colors them. Only used on the main thread. */
final class IconTracker {

    private static final int NONE = 0;
    private static final int BY_SLOT = -1;

    private static final class Icon {
        /** Rules.WIFI or Rules.MOBILE. */
        final int kind;
        boolean colored;

        Icon(int kind) {
            this.kind = kind;
        }
    }

    private final Map<View, Icon> icons = new WeakHashMap<>();
    private final Map<Class<?>, Integer> kinds = new WeakHashMap<>();
    private final Map<Integer, Paint> paints = new HashMap<>();
    private final Set<String> others = new LinkedHashSet<>();
    private Rules rules = Rules.DEFAULTS;
    private int route;

    void onAttached(View v) {
        Icon icon = icons.get(v);
        if (icon == null) {
            int kind = kindOf(v);
            if (kind == NONE) return;
            icon = new Icon(kind);
            icons.put(v, icon);
            MainHook.log("found " + (kind == Rules.WIFI ? "Wi-Fi" : "mobile") + " icon " + v.getClass().getName());
        }
        color(v, icon);
    }

    /** What to color now. The route is Rules.WIFI or Rules.MOBILE, or 0 without a VPN. */
    void update(Rules rules, int route) {
        this.rules = rules;
        this.route = route;
        for (Map.Entry<View, Icon> e : icons.entrySet()) {
            if (e.getKey() != null) color(e.getKey(), e.getValue());
        }
    }

    /** For the status in the app. */
    String describe() {
        int wifi = 0, mobile = 0, colored = 0;
        for (Map.Entry<View, Icon> e : icons.entrySet()) {
            if (e.getKey() == null || !e.getKey().isAttachedToWindow()) continue;
            if (e.getValue().kind == Rules.WIFI) wifi++;
            else mobile++;
            if (e.getValue().colored) colored++;
        }
        String text = "Icons: " + wifi + " Wi-Fi, " + mobile + " mobile, " + colored + " colored";
        return wifi > 0 && mobile > 0 || others.isEmpty() ? text : text + "\nOther views: " + others;
    }

    private int kindOf(View v) {
        Integer kind = kinds.get(v.getClass());
        if (kind == null) {
            kind = kindOf(v.getClass());
            kinds.put(v.getClass(), kind);
            String name = v.getClass().getSimpleName();
            if (kind == NONE && name.matches(".*(Wifi|Mobile|Signal|StatusIcon).*") && others.size() < 20) others.add(name);
        }
        if (kind == BY_SLOT) return kindOfSlot(v);
        if (kind == NONE && v instanceof ImageView) return kindOfImage((ImageView) v);
        return kind;
    }

    /**
     * ColorOS: OplusModernStatusBarWifiView and OplusModernStatusBarMobileView, which extend Android's
     * ModernStatusBar... classes. OplusSingleBindableStatusBarComposeIconView shows two SIMs in one icon.
     */
    private static int kindOf(Class<?> type) {
        for (Class<?> c = type; c != null && c != View.class; c = c.getSuperclass()) {
            String name = c.getName();
            if (name.endsWith("StatusBarWifiView")) return Rules.WIFI;
            if (name.endsWith("StatusBarMobileView")) return Rules.MOBILE;
            if (name.contains("SingleBindableStatusBar")) return BY_SLOT;
        }
        return NONE;
    }

    private static int kindOfSlot(View v) {
        try {
            String slot = String.valueOf(v.getClass().getMethod("getSlot").invoke(v));
            if (slot.startsWith("wifi")) return Rules.WIFI;
            if (slot.startsWith("mobile") || slot.startsWith("stacked_mobile")) return Rules.MOBILE;
        } catch (Exception ignored) {
            // Another icon that has no slot yet.
        }
        return NONE;
    }

    /** For systems with other classes: goes by the ids of the image and the views around it. */
    private int kindOfImage(ImageView image) {
        StringBuilder b = new StringBuilder();
        View v = image;
        for (int i = 0; i < 8; i++) {
            if (v.getId() != View.NO_ID) {
                try {
                    b.append(v.getResources().getResourceEntryName(v.getId())).append(' ');
                } catch (RuntimeException ignored) {
                    // An id that was made up at run time.
                }
            }
            if (!(v.getParent() instanceof View)) break;
            v = (View) v.getParent();
            // The view around it is colored as a whole.
            if (icons.containsKey(v)) return NONE;
        }
        String ids = b.toString().toLowerCase();
        if (!ids.contains("system_icon_area") && !ids.contains("system_icons")) return NONE;
        if (ids.contains("status_icons_container") || ids.contains("notification_icon_area") || ids.contains("vpn")) return NONE;
        if (ids.contains("wifi") || ids.contains("wlan")) return Rules.WIFI;
        if (ids.contains("mobile") || ids.contains("signal_cluster") || ids.contains("signal_icon") || ids.contains("cellular")) return Rules.MOBILE;
        return NONE;
    }

    /**
     * Colors whatever the view draws, text and Compose included, and leaves the system's own colors
     * underneath alone. So they are right again as soon as the layer is gone.
     */
    private void color(View v, Icon icon) {
        int mode = v.getResources().getConfiguration().uiMode & Configuration.UI_MODE_NIGHT_MASK;
        int tint = rules.tint(icon.kind, route, mode == Configuration.UI_MODE_NIGHT_YES);
        // Repeated while colored, because an animation of the system can replace the layer.
        if (tint != 0) v.setLayerType(View.LAYER_TYPE_HARDWARE, paint(tint));
        else if (icon.colored) v.setLayerType(View.LAYER_TYPE_NONE, null);
        icon.colored = tint != 0;
    }

    private Paint paint(int color) {
        Paint paint = paints.get(color);
        if (paint == null) {
            if (paints.size() > 8) paints.clear();
            paint = new Paint();
            paint.setColorFilter(new PorterDuffColorFilter(color, PorterDuff.Mode.SRC_IN));
            paints.put(color, paint);
        }
        return paint;
    }
}
