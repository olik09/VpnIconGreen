package com.vpnicon.green;

import android.content.res.Configuration;
import android.graphics.BlendMode;
import android.graphics.ColorMatrix;
import android.graphics.ColorMatrixColorFilter;
import android.graphics.LinearGradient;
import android.graphics.Paint;
import android.graphics.PorterDuff;
import android.graphics.PorterDuffColorFilter;
import android.graphics.RenderEffect;
import android.graphics.Shader;
import android.os.Build;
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
        /** The gradient that the view has now, or null. */
        String gradient;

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
            final Icon added = icon;
            // A gradient has to fit the size of the icon.
            v.addOnLayoutChangeListener((view, l, t, r, b, oldL, oldT, oldR, oldB) -> {
                if (added.gradient != null && (r - l != oldR - oldL || b - t != oldB - oldT)) color(view, added);
            });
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
        boolean night = mode == Configuration.UI_MODE_NIGHT_YES;
        int tint = rules.tint(icon.kind, route, night);
        boolean gradient = tint != 0 && rules.gradient() && Build.VERSION.SDK_INT >= 31;
        if (gradient) {
            if (icon.colored && icon.gradient == null) v.setLayerType(View.LAYER_TYPE_NONE, null);
            String wanted = v.getWidth() + "x" + v.getHeight() + " " + night + " " + rules.hashCode();
            if (!wanted.equals(icon.gradient)) Gradient.apply(v, rules, night);
            icon.gradient = wanted;
        } else {
            if (icon.gradient != null) Gradient.remove(v);
            // Repeated while colored, because an animation of the system can replace the layer.
            if (tint != 0) v.setLayerType(View.LAYER_TYPE_HARDWARE, paint(tint));
            else if (icon.colored && icon.gradient == null) v.setLayerType(View.LAYER_TYPE_NONE, null);
            icon.gradient = null;
        }
        icon.colored = tint != 0;
    }

    /** Needs Android 12. */
    private static final class Gradient {

        static void apply(View v, Rules rules, boolean night) {
            int w = v.getWidth(), h = v.getHeight();
            if (w == 0 || h == 0) {
                v.setRenderEffect(null);
                return;
            }
            float from = rules.fadeStart(), to = rules.fadeEnd();
            int second = rules.second(night);
            // SRC_IN draws the gradient in the shape of the icon. SRC_ATOP does too, but shows the icon where the
            // gradient is transparent.
            BlendMode mode = second == Rules.ORIGINAL ? BlendMode.SRC_ATOP : BlendMode.SRC_IN;
            if (second == Rules.ORIGINAL || second == Rules.TRANSPARENT) second = rules.color(night) & 0xffffff;
            LinearGradient shader = rules.upward()
                ? new LinearGradient(0, h * (1 - from), 0, h * (1 - to), rules.color(night), second, Shader.TileMode.CLAMP)
                : new LinearGradient(w * from, 0, w * to, 0, rules.color(night), second, Shader.TileMode.CLAMP);
            RenderEffect effect = RenderEffect.createBlendModeEffect(RenderEffect.createOffsetEffect(0, 0),
                RenderEffect.createShaderEffect(shader), mode);
            if (rules.transparency() > 0) {
                ColorMatrix fainter = new ColorMatrix();
                fainter.setScale(1, 1, 1, rules.opacity());
                effect = RenderEffect.createColorFilterEffect(new ColorMatrixColorFilter(fainter), effect);
            }
            v.setRenderEffect(effect);
        }

        static void remove(View v) {
            v.setRenderEffect(null);
        }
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
