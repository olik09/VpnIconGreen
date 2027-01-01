package com.vpnicon.green;

import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.Intent;
import android.content.IntentFilter;
import android.net.ConnectivityManager;
import android.net.Network;
import android.net.NetworkCapabilities;
import android.net.NetworkRequest;
import android.net.wifi.WifiInfo;
import android.net.wifi.WifiManager;
import android.os.Build;
import android.os.Handler;
import android.os.HandlerThread;
import android.os.Looper;
import android.os.PowerManager;

/** Runs inside SystemUI: watches the VPN and the settings, and tells the icons. */
final class Monitor {

    private static final long CHECK_MS = 3000;
    /** Networks come and go in bursts. */
    private static final long SETTLE_MS = 300;

    private final Context context;
    private final IconTracker icons;
    private final Handler main = new Handler(Looper.getMainLooper());
    private final ConnectivityManager connectivity;
    private final WifiManager wifiManager;
    private final PowerManager power;
    private final VpnDetector detector;

    // These are only used on the worker thread.
    private Handler worker;
    private Rules rules = Rules.DEFAULTS;
    private String state = "";

    /** Written on the main thread. */
    private volatile String iconState = "";

    Monitor(Context context, IconTracker icons) {
        this.context = context;
        this.icons = icons;
        connectivity = (ConnectivityManager) context.getSystemService(Context.CONNECTIVITY_SERVICE);
        wifiManager = (WifiManager) context.getSystemService(Context.WIFI_SERVICE);
        power = (PowerManager) context.getSystemService(Context.POWER_SERVICE);
        detector = new VpnDetector(connectivity);
    }

    void start() {
        HandlerThread thread = new HandlerThread("VpnIconGreen");
        thread.start();
        worker = new Handler(thread.getLooper());
        worker.post(this::listen);
        worker.post(check);
    }

    private void listen() {
        try {
            rules = Remote.load(context);
        } catch (RuntimeException e) {
            MainHook.log("cannot load the settings: " + e);
        }
        try {
            IntentFilter filter = new IntentFilter(Remote.ACTION);
            if (Build.VERSION.SDK_INT >= 33) {
                context.registerReceiver(settings, filter, Remote.PERMISSION, worker, Context.RECEIVER_EXPORTED);
            } else {
                context.registerReceiver(settings, filter, Remote.PERMISSION, worker);
            }
        } catch (RuntimeException e) {
            MainHook.log("cannot listen for settings: " + e);
        }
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
            MainHook.log("cannot watch networks: " + e);
        }
    }

    private final BroadcastReceiver settings = new BroadcastReceiver() {
        @Override
        public void onReceive(Context c, Intent message) {
            Rules sent = Remote.rules(message);
            if (!sent.equals(rules)) {
                rules = sent;
                try {
                    Remote.save(context, rules);
                } catch (RuntimeException e) {
                    MainHook.log("cannot save the settings: " + e);
                }
                check.run();
            }
            if (isOrderedBroadcast()) setResult(1, state + "\n" + iconState, null);
        }
    };

    private void checkSoon() {
        worker.removeCallbacks(check);
        worker.postDelayed(check, SETTLE_MS);
    }

    private final Runnable check = new Runnable() {
        @Override
        public void run() {
            try {
                if (power.isInteractive()) update();
            } catch (Throwable e) {
                setState("Cannot check: " + e);
            }
            worker.removeCallbacks(this);
            worker.postDelayed(this, CHECK_MS);
        }
    };

    private void update() {
        String reason = detector.find();
        boolean wifi = isWifiConnected();
        setState("VPN: " + (reason != null ? "on (" + reason + ")" : "off")
            + ", Wi-Fi: " + (wifi ? "on" : "off") + detector.problem());
        int route = reason == null ? 0 : wifi ? Rules.WIFI : Rules.MOBILE;
        Rules now = rules;
        main.post(() -> {
            try {
                icons.update(now, route);
                iconState = icons.describe();
            } catch (RuntimeException e) {
                iconState = "Cannot color: " + e;
            }
        });
    }

    private void setState(String text) {
        if (!text.equals(state)) MainHook.log(text);
        state = text;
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
}
