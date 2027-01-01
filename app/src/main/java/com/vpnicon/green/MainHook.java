package com.vpnicon.green;

import android.app.Application;
import android.app.Instrumentation;
import android.os.Looper;
import android.view.View;

import de.robv.android.xposed.IXposedHookLoadPackage;
import de.robv.android.xposed.XC_MethodHook;
import de.robv.android.xposed.XposedBridge;
import de.robv.android.xposed.XposedHelpers;
import de.robv.android.xposed.callbacks.XC_LoadPackage;

/**
 * LSPosed creates this object before the process has a main looper. So nothing here may use one
 * before SystemUI's application has started.
 */
public class MainHook implements IXposedHookLoadPackage {

    private static final String SYSTEM_UI = "com.android.systemui";

    private final IconTracker icons = new IconTracker();
    private Monitor monitor;

    @Override
    public void handleLoadPackage(XC_LoadPackage.LoadPackageParam lpparam) {
        if (!SYSTEM_UI.equals(lpparam.packageName) || !SYSTEM_UI.equals(lpparam.processName)) return;
        hook(Instrumentation.class, "callApplicationOnCreate", Application.class, new XC_MethodHook() {
            @Override
            protected void afterHookedMethod(MethodHookParam param) {
                Application app = (Application) param.args[0];
                if (monitor != null || !SYSTEM_UI.equals(app.getPackageName())) return;
                try {
                    monitor = new Monitor(app, icons);
                    monitor.start();
                    log("started");
                } catch (Throwable e) {
                    log("cannot start: " + e);
                }
            }
        });
        hook(View.class, "onAttachedToWindow", new XC_MethodHook() {
            @Override
            protected void afterHookedMethod(MethodHookParam param) {
                if (Looper.myLooper() != Looper.getMainLooper()) return;
                try {
                    icons.onAttached((View) param.thisObject);
                } catch (Throwable e) {
                    log("cannot look at a view: " + e);
                }
            }
        });
        log("loaded");
    }

    private static void hook(Class<?> type, String method, Object... parametersAndHook) {
        try {
            XposedHelpers.findAndHookMethod(type, method, parametersAndHook);
        } catch (Throwable e) {
            log("cannot hook " + method + ": " + e);
        }
    }

    static void log(String message) {
        XposedBridge.log("[VpnIconGreen] " + message);
    }
}
