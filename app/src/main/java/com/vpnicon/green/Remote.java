package com.vpnicon.green;

import android.content.Context;
import android.content.Intent;
import android.content.SharedPreferences;

/**
 * How the app and the module inside SystemUI talk. The app sends its settings, which SystemUI keeps, so
 * the app need not run. The module answers with its state. Only this app may send, see PERMISSION.
 */
final class Remote {

    static final String ACTION = "com.vpnicon.green.SETTINGS";
    /** Android grants it only to apps signed with the same key. */
    static final String PERMISSION = "com.vpnicon.green.permission.SETTINGS";

    private static final String PREFS = "vpnicongreen";

    private Remote() {}

    static Intent message(Rules rules) {
        return new Intent(ACTION).setPackage("com.android.systemui").addFlags(Intent.FLAG_RECEIVER_FOREGROUND)
            .putExtra("light", rules.light).putExtra("dark", rules.dark).putExtra("enabled", rules.enabled);
    }

    static Rules rules(Intent message) {
        return new Rules(message.getIntExtra("light", Rules.GREEN), message.getIntExtra("dark", Rules.GREEN),
            message.getIntExtra("enabled", Rules.ALL));
    }

    /** Settings of whichever app runs this: both sides keep their own copy. */
    static Rules load(Context context) {
        SharedPreferences p = prefs(context);
        return new Rules(p.getInt("light", Rules.GREEN), p.getInt("dark", Rules.GREEN), p.getInt("enabled", Rules.ALL));
    }

    static void save(Context context, Rules rules) {
        prefs(context).edit().putInt("light", rules.light).putInt("dark", rules.dark).putInt("enabled", rules.enabled).apply();
    }

    /** Readable before the phone is unlocked for the first time. */
    private static SharedPreferences prefs(Context context) {
        return context.createDeviceProtectedStorageContext().getSharedPreferences(PREFS, Context.MODE_PRIVATE);
    }
}
