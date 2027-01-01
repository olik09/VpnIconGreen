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
        Intent message = new Intent(ACTION).setPackage("com.android.systemui").addFlags(Intent.FLAG_RECEIVER_FOREGROUND);
        int[] values = rules.values();
        for (int i = 0; i < values.length; i++) message.putExtra(Rules.KEYS[i], values[i]);
        return message;
    }

    static Rules rules(Intent message) {
        int[] values = Rules.DEFAULTS.values();
        for (int i = 0; i < values.length; i++) values[i] = message.getIntExtra(Rules.KEYS[i], values[i]);
        return new Rules(values);
    }

    /** Settings of whichever app runs this: both sides keep their own copy. */
    static Rules load(Context context) {
        SharedPreferences prefs = prefs(context);
        int[] values = Rules.DEFAULTS.values();
        for (int i = 0; i < values.length; i++) values[i] = prefs.getInt(Rules.KEYS[i], values[i]);
        return new Rules(values);
    }

    static void save(Context context, Rules rules) {
        SharedPreferences.Editor editor = prefs(context).edit();
        int[] values = rules.values();
        for (int i = 0; i < values.length; i++) editor.putInt(Rules.KEYS[i], values[i]);
        editor.apply();
    }

    /** Readable before the phone is unlocked for the first time. */
    private static SharedPreferences prefs(Context context) {
        return context.createDeviceProtectedStorageContext().getSharedPreferences(PREFS, Context.MODE_PRIVATE);
    }
}
