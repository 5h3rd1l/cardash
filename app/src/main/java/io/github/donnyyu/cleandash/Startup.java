package io.github.donnyyu.cleandash;

import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.Intent;
import android.content.SharedPreferences;
import android.os.Build;
import android.os.Handler;
import android.os.Looper;
import android.os.SystemClock;
import android.os.UserManager;
import android.provider.Settings;
import android.util.Log;

/**
 * Opens CleanDash when the car starts, for head units whose firmware opens its own launcher first whatever
 * the Home setting says. The stock launcher is never touched; this only brings CleanDash in front of it.
 */
public class Startup extends BroadcastReceiver {

    private static final String AUTO_OPEN = "auto_open";
    private static final String GREETED_BOOT = "greeted_boot";
    /** The stock launcher may come up after CleanDash, so look again a few times. */
    private static final long[] CHECKS_MS = {0, 2000, 5000, 10000, 20000};
    private static final long REPEAT_GUARD_MS = 60 * 1000;
    private static final long LONG_SLEEP_MS = 5 * 60 * 1000;

    private static final Handler main = new Handler(Looper.getMainLooper());
    private static long openedAt = -REPEAT_GUARD_MS;
    private static long screenOffAt = -1;

    /** Kept up to date by MainActivity. */
    static boolean showing;
    /** Set once the person touches CleanDash: from then on, what is on screen is their choice. */
    static boolean touched;

    private static SharedPreferences prefs(Context context) {
        return context.getSharedPreferences("startup", Context.MODE_PRIVATE);
    }

    static boolean autoOpen(Context context) {
        return prefs(context).getBoolean(AUTO_OPEN, true);
    }

    static void setAutoOpen(Context context, boolean on) {
        prefs(context).edit().putBoolean(AUTO_OPEN, on).apply();
    }

    /** Since Android 10 an app may only open itself from the background with "display over other apps". */
    static boolean needsPermission(Context context) {
        return Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q && autoOpen(context)
                && !Settings.canDrawOverlays(context);
    }

    @Override
    public void onReceive(Context context, Intent intent) {
        String action = intent.getAction();
        if (!Intent.ACTION_BOOT_COMPLETED.equals(action) && !Intent.ACTION_LOCKED_BOOT_COMPLETED.equals(action)) return;
        // LOCKED_BOOT_COMPLETED comes earlier, but settings can't be read until storage is unlocked
        if (!context.getSystemService(UserManager.class).isUserUnlocked()) return;
        open(context);
    }

    private static void open(Context context) {
        long now = SystemClock.elapsedRealtime();
        if (!autoOpen(context) || now - openedAt < REPEAT_GUARD_MS) return;
        openedAt = now;
        touched = false;
        Context app = context.getApplicationContext();
        for (long delay : CHECKS_MS) {
            main.postDelayed(() -> {
                if (!showing && !touched) bringToFront(app);
            }, delay);
        }
    }

    private static void bringToFront(Context context) {
        try {
            context.startActivity(new Intent(context, MainActivity.class)
                    .setAction(Intent.ACTION_MAIN)
                    .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK));
        } catch (RuntimeException e) {
            Log.w("CleanDash", "could not open at startup", e);
        }
    }

    /** Greets the first time Home is shown after each boot. */
    static void greetAfterBoot(Context context) {
        int boot = Settings.Global.getInt(context.getContentResolver(), Settings.Global.BOOT_COUNT, 0);
        if (prefs(context).getInt(GREETED_BOOT, -1) == boot) return;
        prefs(context).edit().putInt(GREETED_BOOT, boot).apply();
        Welcome.onPowerOn(context);
        BluetoothSound.onStartup(context);
    }

    /** Turning the car off for a short while often only puts the unit to sleep, with no boot after it. */
    static void onScreen(Context context, boolean on) {
        long now = SystemClock.elapsedRealtime(); // keeps counting during sleep
        if (!on) {
            screenOffAt = now;
            return;
        }
        boolean longSleep = screenOffAt >= 0 && now - screenOffAt >= LONG_SLEEP_MS;
        screenOffAt = -1;
        if (!longSleep) return;
        open(context);
        Welcome.onPowerOn(context);
        BluetoothSound.onStartup(context);
    }
}
