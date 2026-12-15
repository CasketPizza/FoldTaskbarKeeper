package local.fold.squarebridge;

import android.accessibilityservice.AccessibilityService;
import android.content.SharedPreferences;
import android.graphics.Color;
import android.graphics.PixelFormat;
import android.os.Handler;
import android.os.Looper;
import android.os.SystemClock;
import android.util.Log;
import android.view.View;
import android.view.WindowManager;
import android.view.WindowManager.LayoutParams;

/** Optional, non-interactive black cover. The launcher never waits for this view. */
final class Transition {
    private final AccessibilityService service;
    private final Handler main = new Handler(Looper.getMainLooper());
    private final Runnable dismiss = this::clear;
    private View layer;
    private long started;

    Transition(AccessibilityService service) {
        this.service = service;
    }

    void begin() {
        if (layer != null || !RedirectTile.prefs(service).getBoolean("black", false)) return;
        LayoutParams p = new LayoutParams(-1, -1, LayoutParams.TYPE_ACCESSIBILITY_OVERLAY,
                LayoutParams.FLAG_NOT_FOCUSABLE | LayoutParams.FLAG_NOT_TOUCHABLE
                        | LayoutParams.FLAG_LAYOUT_IN_SCREEN, PixelFormat.OPAQUE);
        p.setTitle("Keeper transition");
        p.setFitInsetsTypes(0);
        p.layoutInDisplayCutoutMode = LayoutParams.LAYOUT_IN_DISPLAY_CUTOUT_MODE_ALWAYS;
        p.windowAnimations = 0;
        View view = new View(service);
        view.setImportantForAccessibility(View.IMPORTANT_FOR_ACCESSIBILITY_NO);
        view.setBackgroundColor(Color.BLACK);
        try {
            service.getSystemService(WindowManager.class).addView(view, p);
            layer = view;
            started = SystemClock.uptimeMillis();
            main.postDelayed(dismiss, 1000);
            Log.d("KeeperTransition", "Black attached");
        } catch (RuntimeException unavailable) {
            Log.w("KeeperTransition", "Overlay unavailable", unavailable);
        }
    }

    void onDestination() {
        if (layer == null) return;
        SharedPreferences prefs = RedirectTile.prefs(service);
        long end = Math.max(started + prefs.getInt("minimum", 200),
                SystemClock.uptimeMillis() + prefs.getInt("tail", 50));
        main.postAtTime(dismiss, Math.min(end, started + 1000));
    }

    void clear() {
        main.removeCallbacks(dismiss);
        if (layer == null) return;
        try {
            service.getSystemService(WindowManager.class).removeViewImmediate(layer);
        } catch (IllegalArgumentException ignored) { /* Display already detached. */ }
        layer = null;
        Log.d("KeeperTransition", "Black removed");
    }
}
