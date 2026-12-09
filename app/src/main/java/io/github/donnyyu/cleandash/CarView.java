package io.github.donnyyu.cleandash;

import android.animation.ValueAnimator;
import android.content.Context;
import android.content.SharedPreferences;
import android.graphics.Canvas;
import android.graphics.drawable.Drawable;
import android.util.AttributeSet;
import android.view.View;
import android.view.animation.DecelerateInterpolator;

import java.util.ArrayList;
import java.util.List;

/**
 * A picture of the owner's car, parked against the right edge, driving in from the right when it is shown. Tap for the
 * next colour, hold for the next car. Each car remembers its own colour.
 *
 * <p>The pictures are drawables named {@code car_<car>_<colour>}, rendered elsewhere and kept out of the repository
 * (see CONTRIBUTING.md), so they are looked up by name. A build without them has no cars: the view then stays empty
 * and {@link #hasPictures} is false.
 */
public class CarView extends View {

    /** The cars, each with its colours in order; a car or colour without a picture in this build is skipped. */
    private static final String[][] CARS = {
            // Suzuki Jimny Sierra JB74, Japanese 2022 colours; the first is the owner's.
            {"sierra", "ivory", "kinetic", "jungle", "blue", "gray", "silver", "black", "white"},
            {"voxsierra", "ivory", "kinetic", "jungle", "blue", "gray", "silver", "black", "white"},
            // Honda N-BOX Custom JF3, 2021 colours; the first is the owner's.
            {"nbox", "red", "sunwhite", "platinum", "black", "silver", "meteoroid", "blue", "purple", "bronze"},
            {"voxnbox", "red", "sunwhite", "platinum", "black", "silver", "meteoroid", "blue", "purple", "bronze"},
    };
    private static final String KEY_CAR = "car_model";
    private static final String KEY_COLOR = "car_color_";

    private static List<int[]> pictures;

    private final SharedPreferences prefs;
    private final List<int[]> cars;
    private int car;
    private int color;
    private Drawable body;

    /** 1 = still off to the right, 0 = parked. */
    private float away;
    private ValueAnimator driveIn;

    public CarView(Context context, AttributeSet attrs) {
        super(context, attrs);
        prefs = context.getSharedPreferences("home", Context.MODE_PRIVATE);
        cars = pictures(context);
        if (cars.isEmpty()) return;
        car = Math.floorMod(prefs.getInt(KEY_CAR, 0), cars.size());
        load();
        setOnClickListener(v -> {
            color = (color + 1) % cars.get(car).length;
            prefs.edit().putInt(KEY_COLOR + car, color).apply();
            load();
            invalidate();
        });
        setOnLongClickListener(v -> {
            car = (car + 1) % cars.size();
            prefs.edit().putInt(KEY_CAR, car).apply();
            load();
            driveIn();
            return true;
        });
    }

    /** Whether this build has any car pictures. */
    static boolean hasPictures(Context context) {
        return !pictures(context).isEmpty();
    }

    /** Drawable ids per car, only the colours this build has a picture for. */
    private static List<int[]> pictures(Context context) {
        if (pictures == null) {
            List<int[]> found = new ArrayList<>();
            for (String[] carColors : CARS) {
                List<Integer> ids = new ArrayList<>();
                for (int i = 1; i < carColors.length; i++) {
                    // Found by name on purpose: the pictures are not in the repository, so not in R.
                    @SuppressWarnings("DiscouragedApi")
                    int id = context.getResources().getIdentifier(
                            "car_" + carColors[0] + "_" + carColors[i], "drawable", context.getPackageName());
                    if (id != 0) ids.add(id);
                }
                if (!ids.isEmpty()) found.add(ids.stream().mapToInt(Integer::intValue).toArray());
            }
            pictures = found;
        }
        return pictures;
    }

    private void load() {
        int[] colors = cars.get(car);
        color = Math.floorMod(prefs.getInt(KEY_COLOR + car, 0), colors.length);
        body = getContext().getDrawable(colors[color]);
        setContentDescription(getContext().getString(R.string.car_description));
    }

    @Override
    protected void onMeasure(int widthMeasureSpec, int heightMeasureSpec) {
        super.onMeasure(widthMeasureSpec, heightMeasureSpec);
        // No pictures in this build: take the width given (the layouts' gap) but no height, as the gap did before.
        if (body == null) setMeasuredDimension(getMeasuredWidth(), 0);
    }

    @Override
    protected void onAttachedToWindow() {
        super.onAttachedToWindow();
        if (body != null) driveIn();
    }

    @Override
    protected void onDetachedFromWindow() {
        if (driveIn != null) driveIn.cancel();
        super.onDetachedFromWindow();
    }

    private void driveIn() {
        if (driveIn != null) driveIn.cancel();
        driveIn = ValueAnimator.ofFloat(1f, 0f);
        driveIn.setDuration(1600);
        driveIn.setInterpolator(new DecelerateInterpolator(2.2f));
        driveIn.addUpdateListener(a -> {
            away = (float) a.getAnimatedValue();
            invalidate();
        });
        driveIn.start();
    }

    @Override
    protected void onDraw(Canvas canvas) {
        if (body == null) return;
        float w = getWidth() - getPaddingLeft() - getPaddingRight();
        float h = getHeight() - getPaddingTop() - getPaddingBottom();
        if (w <= 0 || h <= 0) return;
        float iw = body.getIntrinsicWidth();
        float ih = body.getIntrinsicHeight();
        float s = Math.min(w / iw, h / ih);
        // Parked against the right edge, nose to the left: it faces the clock across the gap.
        float x0 = getPaddingLeft() + w - iw * s;
        float y0 = getPaddingTop() + (h - ih * s) / 2f;
        x0 += away * (getWidth() - x0);
        body.setBounds(Math.round(x0), Math.round(y0), Math.round(x0 + iw * s), Math.round(y0 + ih * s));
        body.draw(canvas);
    }
}
