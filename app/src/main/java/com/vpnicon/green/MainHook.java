package com.vpnicon.green;

import android.content.Context;
import android.graphics.Color;
import android.graphics.Paint;
import android.graphics.PorterDuff;
import android.graphics.PorterDuffColorFilter;
import android.net.ConnectivityManager;
import android.net.Network;
import android.net.NetworkCapabilities;
import android.net.NetworkRequest;
import android.net.wifi.WifiInfo;
import android.net.wifi.WifiManager;
import android.os.Handler;
import android.os.HandlerThread;
import android.os.Looper;
import android.os.PowerManager;
import android.view.View;
import android.widget.ImageView;

import java.util.Map;
import java.util.WeakHashMap;

import de.robv.android.xposed.IXposedHookLoadPackage;
import de.robv.android.xposed.XC_MethodHook;
import de.robv.android.xposed.XposedBridge;
import de.robv.android.xposed.XposedHelpers;
import de.robv.android.xposed.callbacks.XC_LoadPackage;

public class MainHook implements IXposedHookLoadPackage {

    private static final String TAG = "VpnIconGreen";
    private static final String SYSTEM_UI = "com.android.systemui";
    private static final int VPN_GREEN = Color.parseColor("#4CAF50");
    private static final long CHECK_MS = 3000;
    /** Networks come and go in bursts. */
    private static final long SETTLE_MS = 300;

    private enum Kind { NONE, WIFI, MOBILE, BY_SLOT }

    private static final class Icon {
        final Kind kind;
        boolean green;

        Icon(Kind kind) {
            this.kind = kind;
        }
    }

    // All of these are only used on the main thread.
    private final Map<View, Icon> icons = new WeakHashMap<>();
    private final Map<Class<?>, Kind> kinds = new WeakHashMap<>();
    private final Paint greenPaint = new Paint();
    private boolean started;
    private boolean vpn;
    private boolean wifi;

    private final Handler main = new Handler(Looper.getMainLooper());

    // These are only used on the worker thread.
    private Handler worker;
    private VpnDetector detector;
    private ConnectivityManager connectivity;
    private WifiManager wifiManager;
    private PowerManager power;
    private String lastLog = "";

    @Override
    public void handleLoadPackage(XC_LoadPackage.LoadPackageParam lpparam) {
        if (!SYSTEM_UI.equals(lpparam.packageName) || !SYSTEM_UI.equals(lpparam.processName)) return;
        greenPaint.setColorFilter(new PorterDuffColorFilter(VPN_GREEN, PorterDuff.Mode.SRC_IN));
        try {
            XposedHelpers.findAndHookMethod(View.class, "onAttachedToWindow", new XC_MethodHook() {
                @Override
                protected void afterHookedMethod(MethodHookParam param) {
                    try {
                        onAttached((View) param.thisObject);
                    } catch (Throwable e) {
                        log("cannot look at a view: " + e);
                    }
                }
            });
            log("loaded");
        } catch (Throwable e) {
            log("cannot hook: " + e);
        }
    }

    // ---- Icons

    private void onAttached(View v) {
        if (Looper.myLooper() != Looper.getMainLooper()) return;
        Icon icon = icons.get(v);
        if (icon == null) {
            Kind kind = kindOf(v);
            if (kind == Kind.NONE) return;
            icon = new Icon(kind);
            icons.put(v, icon);
            log("found " + kind + " icon " + v.getClass().getName());
        }
        start(v.getContext());
        color(v, icon);
    }

    private Kind kindOf(View v) {
        Kind kind = kinds.get(v.getClass());
        if (kind == null) {
            kind = kindOf(v.getClass());
            kinds.put(v.getClass(), kind);
        }
        if (kind == Kind.BY_SLOT) return kindOfSlot(v);
        if (kind == Kind.NONE && v instanceof ImageView) return kindOfImage((ImageView) v);
        return kind;
    }

    /**
     * ColorOS: OplusModernStatusBarWifiView and OplusModernStatusBarMobileView, which extend Android's
     * ModernStatusBar... classes. OplusSingleBindableStatusBarComposeIconView shows two SIMs in one icon.
     */
    private static Kind kindOf(Class<?> type) {
        for (Class<?> c = type; c != null && c != View.class; c = c.getSuperclass()) {
            String name = c.getName();
            if (name.endsWith("StatusBarWifiView")) return Kind.WIFI;
            if (name.endsWith("StatusBarMobileView")) return Kind.MOBILE;
            if (name.contains("SingleBindableStatusBar")) return Kind.BY_SLOT;
        }
        return Kind.NONE;
    }

    private static Kind kindOfSlot(View v) {
        try {
            String slot = String.valueOf(XposedHelpers.callMethod(v, "getSlot"));
            if (slot.startsWith("wifi")) return Kind.WIFI;
            if (slot.startsWith("mobile") || slot.startsWith("stacked_mobile")) return Kind.MOBILE;
        } catch (Throwable ignored) {
            // Another icon that has no slot yet.
        }
        return Kind.NONE;
    }

    /** For systems with other classes: goes by the ids of the image and the views around it. */
    private Kind kindOfImage(ImageView image) {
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
            if (icons.containsKey(v)) return Kind.NONE;
        }
        String ids = b.toString().toLowerCase();
        if (!ids.contains("system_icon_area") && !ids.contains("system_icons")) return Kind.NONE;
        if (ids.contains("status_icons_container") || ids.contains("notification_icon_area") || ids.contains("vpn")) return Kind.NONE;
        if (ids.contains("wifi") || ids.contains("wlan")) return Kind.WIFI;
        if (ids.contains("mobile") || ids.contains("signal_cluster") || ids.contains("signal_icon") || ids.contains("cellular")) return Kind.MOBILE;
        return Kind.NONE;
    }

    /**
     * Colors whatever the view draws, text and Compose included, and leaves the system's own colors
     * underneath alone. So they are right again as soon as the layer is gone.
     */
    private void color(View v, Icon icon) {
        boolean green = vpn && (icon.kind == Kind.WIFI || !wifi);
        // Repeated while green, because an animation of the system can replace the layer.
        if (green) v.setLayerType(View.LAYER_TYPE_HARDWARE, greenPaint);
        else if (icon.green) v.setLayerType(View.LAYER_TYPE_NONE, null);
        icon.green = green;
    }

    private void show(boolean vpn, boolean wifi) {
        this.vpn = vpn;
        this.wifi = wifi;
        for (Map.Entry<View, Icon> e : icons.entrySet()) color(e.getKey(), e.getValue());
    }

    // ---- State

    private void start(Context context) {
        if (started) return;
        started = true;
        connectivity = (ConnectivityManager) context.getSystemService(Context.CONNECTIVITY_SERVICE);
        wifiManager = (WifiManager) context.getSystemService(Context.WIFI_SERVICE);
        power = (PowerManager) context.getSystemService(Context.POWER_SERVICE);
        detector = new VpnDetector(connectivity);
        HandlerThread thread = new HandlerThread(TAG);
        thread.start();
        worker = new Handler(thread.getLooper());
        worker.post(check);
        try {
            // Without this, a VPN of Android's own would also be noticed, but only at the next check.
            connectivity.registerNetworkCallback(new NetworkRequest.Builder().clearCapabilities().build(),
                new ConnectivityManager.NetworkCallback() {
                    @Override
                    public void onAvailable(Network network) {
                        checkSoon();
                    }

                    @Override
                    public void onLost(Network network) {
                        checkSoon();
                    }
                });
        } catch (RuntimeException e) {
            log("cannot watch networks: " + e);
        }
    }

    private void checkSoon() {
        worker.removeCallbacks(check);
        worker.postDelayed(check, SETTLE_MS);
    }

    private final Runnable check = new Runnable() {
        @Override
        public void run() {
            try {
                if (power == null || power.isInteractive()) update();
            } catch (Throwable e) {
                logOnce("cannot check: " + e);
            }
            worker.removeCallbacks(this);
            worker.postDelayed(this, CHECK_MS);
        }
    };

    private void update() {
        String reason = detector.find();
        final boolean vpn = reason != null;
        final boolean wifi = isWifiConnected();
        logOnce("VPN " + (vpn ? "on (" + reason + ")" : "off") + ", Wi-Fi " + (wifi ? "on" : "off") + detector.problem());
        main.post(new Runnable() {
            @Override
            public void run() {
                show(vpn, wifi);
            }
        });
    }

    private boolean isWifiConnected() {
        try {
            if (wifiManager != null && wifiManager.isWifiEnabled()) {
                WifiInfo info = wifiManager.getConnectionInfo();
                if (info != null && info.getNetworkId() != -1) return true;
            }
        } catch (RuntimeException ignored) {
            // The networks tell as well.
        }
        for (Network n : connectivity.getAllNetworks()) {
            NetworkCapabilities c = connectivity.getNetworkCapabilities(n);
            // A VPN has the transports of the network below it too.
            if (c != null && c.hasTransport(NetworkCapabilities.TRANSPORT_WIFI)
                && !c.hasTransport(NetworkCapabilities.TRANSPORT_VPN)
                && c.hasCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET)) return true;
        }
        return false;
    }

    private void logOnce(String message) {
        if (message.equals(lastLog)) return;
        lastLog = message;
        log(message);
    }

    private static void log(String message) {
        XposedBridge.log("[" + TAG + "] " + message);
    }
}
