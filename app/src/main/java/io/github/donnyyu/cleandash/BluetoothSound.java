package io.github.donnyyu.cleandash;

import android.content.Context;
import android.content.Intent;
import android.content.SharedPreferences;
import android.os.Handler;
import android.os.Looper;

/**
 * Topway units play one sound source at a time and keep Bluetooth music muted until something asks for it,
 * normally by opening the unit's Bluetooth app. That app also takes the request as a broadcast, with no
 * screen shown (found by the CarHome project, github.com/gustavoarechigajr/CarHome). On entering the
 * Bluetooth source the unit sends the phone one play/pause press, so this is never sent repeatedly.
 */
final class BluetoothSound {

    private static final String BLUETOOTH_APP = "com.tw.bt";
    private static final String ACQUIRE = "net.easyconn.a2dp.acquire";
    private static final String AT_STARTUP = "bluetooth_sound";
    /** Leaves room for the greeting and for the unit's own services to come up. */
    private static final long STARTUP_DELAY_MS = 8000;

    private BluetoothSound() {}

    private static SharedPreferences prefs(Context context) {
        return context.getSharedPreferences("startup", Context.MODE_PRIVATE);
    }

    static boolean atStartup(Context context) {
        return prefs(context).getBoolean(AT_STARTUP, true);
    }

    static void setAtStartup(Context context, boolean on) {
        prefs(context).edit().putBoolean(AT_STARTUP, on).apply();
    }

    /** False when this unit doesn't have the Topway Bluetooth app that understands the request. */
    static boolean switchNow(Context context) {
        Intent request = new Intent(ACQUIRE).setPackage(BLUETOOTH_APP);
        try {
            context.getPackageManager().getPackageInfo(BLUETOOTH_APP, 0);
        } catch (android.content.pm.PackageManager.NameNotFoundException e) {
            return false;
        }
        context.sendBroadcast(request);
        return true;
    }

    static void onStartup(Context context) {
        if (!atStartup(context)) return;
        Context app = context.getApplicationContext();
        new Handler(Looper.getMainLooper()).postDelayed(() -> switchNow(app), STARTUP_DELAY_MS);
    }
}
