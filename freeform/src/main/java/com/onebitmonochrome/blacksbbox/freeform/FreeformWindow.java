package com.onebitmonochrome.blacksbbox.freeform;

import android.app.ActivityOptions;
import android.content.Context;
import android.content.Intent;
import android.graphics.Rect;
import android.os.Build;
import android.os.Bundle;
import android.util.DisplayMetrics;
import android.util.Log;
import android.view.WindowManager;

import java.lang.reflect.Method;

/**
 * Freeform (floating window) launch support.
 *
 * Android hides freeform on phones: the windowing mode only takes
 * effect when the device allows it (developer options "Force
 * activities to be resizable" / "Enable freeform windows", or OEM
 * floating-window support). When it does not, the activity simply
 * opens fullscreen, so this is always safe to request.
 */
public final class FreeformWindow {
    private static final String TAG = "FreeformWindow";

    /** Intent extra marking a guest launch as freeform. Consumed by
     *  Bcore's ActivityStack before the guest sees the intent. */
    public static final String EXTRA_FREEFORM = "com.onebitmonochrome.blacksbbox.FREEFORM";

    // WindowConfiguration.WINDOWING_MODE_FREEFORM
    private static final int WINDOWING_MODE_FREEFORM = 5;

    private FreeformWindow() {
    }

    public static Intent mark(Intent intent) {
        if (intent != null) {
            intent.putExtra(EXTRA_FREEFORM, true);
        }
        return intent;
    }

    public static boolean isMarked(Intent intent) {
        return intent != null && intent.getBooleanExtra(EXTRA_FREEFORM, false);
    }

    public static void unmark(Intent intent) {
        if (intent != null) {
            intent.removeExtra(EXTRA_FREEFORM);
        }
    }

    /**
     * ActivityOptions bundle requesting a freeform window covering
     * roughly 85% x 75% of the screen, centered. Returns null below
     * Android 7 (no multi-window), callers then launch normally.
     */
    public static Bundle optionsBundle(Context context) {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.N) {
            return null;
        }
        try {
            ActivityOptions options = ActivityOptions.makeBasic();
            // setLaunchWindowingMode is not public API; reflection is
            // best-effort. Launch bounds alone already ask the system
            // for a floating window on most OEM builds.
            try {
                Method m = ActivityOptions.class.getMethod(
                        "setLaunchWindowingMode", int.class);
                m.invoke(options, WINDOWING_MODE_FREEFORM);
            } catch (Throwable t) {
                Log.w(TAG, "setLaunchWindowingMode unavailable: " + t.getMessage());
            }
            DisplayMetrics metrics = new DisplayMetrics();
            WindowManager wm = (WindowManager) context.getSystemService(Context.WINDOW_SERVICE);
            if (wm != null) {
                wm.getDefaultDisplay().getRealMetrics(metrics);
                int w = (int) (metrics.widthPixels * 0.85f);
                int h = (int) (metrics.heightPixels * 0.75f);
                int left = (metrics.widthPixels - w) / 2;
                int top = (metrics.heightPixels - h) / 2;
                options.setLaunchBounds(new Rect(left, top, left + w, top + h));
            }
            return options.toBundle();
        } catch (Throwable t) {
            Log.w(TAG, "optionsBundle failed", t);
            return null;
        }
    }

    /** Start an activity (e.g. the LainBox UI itself) freeform. */
    public static void startFreeform(Context context, Intent intent) {
        intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK
                | Intent.FLAG_ACTIVITY_MULTIPLE_TASK
                | Intent.FLAG_ACTIVITY_NEW_DOCUMENT);
        Bundle options = optionsBundle(context);
        if (options != null) {
            context.startActivity(intent, options);
        } else {
            context.startActivity(intent);
        }
    }
}
