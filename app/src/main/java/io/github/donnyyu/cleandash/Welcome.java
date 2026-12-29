package io.github.donnyyu.cleandash;

import android.content.Context;
import android.content.SharedPreferences;
import android.graphics.Color;
import android.media.AudioAttributes;
import android.os.Handler;
import android.os.Looper;
import android.os.SystemClock;
import android.speech.tts.TextToSpeech;
import android.speech.tts.UtteranceProgressListener;
import android.util.Log;
import android.view.Gravity;
import android.widget.TextView;
import android.widget.Toast;

/**
 * Greeting shown full-screen and spoken when the car starts. A toast rather than an activity,
 * so it never covers or pauses Home.
 */
final class Welcome {
    private static final String TAG = "CleanDash";
    private static final String DEFAULT_MESSAGE = "Hello Humayun, welcome";
    private static final long REPEAT_GUARD_MS = 60 * 1000;
    private static final long VOICE_RETRY_MS = 10 * 1000;

    private static final Handler main = new Handler(Looper.getMainLooper());
    private static long lastShown = -REPEAT_GUARD_MS;
    private static TextToSpeech tts;

    private static SharedPreferences prefs(Context context) {
        return context.getSharedPreferences("welcome", Context.MODE_PRIVATE);
    }

    static String getMessage(Context context) {
        return prefs(context).getString("message", DEFAULT_MESSAGE);
    }

    /** An empty message switches the greeting off. */
    static void setMessage(Context context, String message) {
        prefs(context).edit().putString("message", message.trim()).apply();
    }

    static void onPowerOn(Context context) {
        // a power-on can send both the boot and the quick-boot broadcast
        long now = SystemClock.elapsedRealtime();
        if (now - lastShown < REPEAT_GUARD_MS) return;
        lastShown = now;
        // right after boot the speech engine may not be up yet, so try the voice once more
        Context app = context.getApplicationContext();
        play(app, () -> main.postDelayed(() -> speak(app, getMessage(app), null), VOICE_RETRY_MS));
    }

    /** Shows and speaks the greeting; onNoVoice (may be null) runs if the unit can't speak it. */
    static void play(Context context, Runnable onNoVoice) {
        String message = getMessage(context);
        if (message.isEmpty()) return;
        Context app = context.getApplicationContext();
        display(app, message);
        speak(app, message, onNoVoice);
    }

    private static void display(Context context, String message) {
        TextView text = new TextView(context);
        text.setText(message);
        text.setTextColor(Color.WHITE);
        text.setTextSize(48);
        text.setGravity(Gravity.CENTER);
        text.setPadding(40, 40, 40, 40);
        text.setBackgroundColor(Color.BLACK);

        Toast toast = new Toast(context);
        toast.setView(text);
        toast.setGravity(Gravity.FILL, 0, 0);
        toast.setDuration(Toast.LENGTH_LONG);
        toast.show();
    }

    private static void speak(Context context, final String message, final Runnable onNoVoice) {
        release();
        // without any speech engine, onInit(ERROR) runs inside this constructor, before tts is set
        tts = new TextToSpeech(context, new TextToSpeech.OnInitListener() {
            @Override public void onInit(int status) {
                if (status != TextToSpeech.SUCCESS || tts == null) {
                    noVoice(onNoVoice);
                    return;
                }
                // no audio focus request, so music that is already playing isn't paused
                tts.setAudioAttributes(new AudioAttributes.Builder()
                        .setUsage(AudioAttributes.USAGE_ASSISTANCE_NAVIGATION_GUIDANCE)
                        .setContentType(AudioAttributes.CONTENT_TYPE_SPEECH).build());
                tts.setOnUtteranceProgressListener(new UtteranceProgressListener() {
                    @Override public void onStart(String id) {}
                    @Override public void onDone(String id) { finish(null, false); }
                    @Override public void onError(String id) { finish(onNoVoice, true); }
                });
                if (tts.speak(message, TextToSpeech.QUEUE_FLUSH, null, "welcome") != TextToSpeech.SUCCESS) {
                    noVoice(onNoVoice);
                }
            }
        });
    }

    /** Speech callbacks arrive on another thread. */
    private static void finish(final Runnable onNoVoice, final boolean failed) {
        main.post(new Runnable() {
            @Override public void run() {
                if (failed) noVoice(onNoVoice);
                release();
            }
        });
    }

    private static void noVoice(Runnable onNoVoice) {
        Log.w(TAG, "welcome: no working text-to-speech voice");
        if (onNoVoice != null) onNoVoice.run();
    }

    private static void release() {
        if (tts != null) tts.shutdown();
        tts = null;
    }
}
