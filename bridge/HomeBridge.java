package local.fold.squarebridge;

import android.accessibilityservice.AccessibilityService;
import android.accessibilityservice.AccessibilityServiceInfo;
import android.content.SharedPreferences;
import android.app.ActivityOptions;
import android.app.KeyguardManager;
import android.content.BroadcastReceiver;
import android.content.IntentFilter;
import android.content.res.Configuration;
import android.content.ComponentName;
import android.content.Intent;
import android.content.Context;
import android.content.pm.ResolveInfo;
import android.hardware.display.DisplayManager;
import android.os.PowerManager;
import android.os.SystemClock;
import android.util.Log;
import android.view.Display;
import android.view.accessibility.AccessibilityEvent;

public final class HomeBridge extends AccessibilityService {
    private static final String ONE = Targets.ONE;
    // Samsung reports the implementation here, not the LauncherActivity alias in dumpsys.
    private static final String HOME_CLASS = ONE + ".Launcher";
    private static final String TAG = "HomeBridge";
    private ComponentName target;
    private Intent launch;
    private final Transition transition = new Transition(this);
    private ShizukuMode mode;
    private boolean awaitingTarget;
    // Separate from "bridge": a count update must never fire the preference
    // listener that clears a transition and reconfigures the target.
    static SharedPreferences stats(Context c) {
        return c.getSharedPreferences("stats", MODE_PRIVATE);
    }

    static long redirects(Context c) {
        return stats(c).getLong("redirects", 0L);
    }
    private final SharedPreferences.OnSharedPreferenceChangeListener changed = (p, key) -> {
        transition.clear();
        if ("target".equals(key)) configureTarget();
        if (ShizukuMode.KEY.equals(key)) mode.refresh();
    };

    private void configureTarget() {
        awaitingTarget = false;
        target = Targets.selection(this);
        if (!Targets.choices(this).containsKey(target)) target = null;
        launch = target == null ? null : Targets.launch(this, target);
        AccessibilityServiceInfo info = getServiceInfo();
        info.packageNames = target == null ? new String[]{ONE} : new String[]{ONE, target.getPackageName()};
        setServiceInfo(info);
    }
    private long lastStart;
    private long lastHomeKey;
    private final android.os.Handler main = new android.os.Handler(android.os.Looper.getMainLooper());
    private final Runnable confirmSettledHome = () -> mode.checkHome(false);
    private boolean listening;
    private final BroadcastReceiver homeKey = new BroadcastReceiver() {
        @Override public void onReceive(Context context, Intent intent) {
            if (Intent.ACTION_SCREEN_OFF.equals(intent.getAction())) {
                main.removeCallbacks(confirmSettledHome);
                lastHomeKey = 0;
                awaitingTarget = false;
                transition.clear();
            } else if (Intent.ACTION_USER_PRESENT.equals(intent.getAction())) {
                Log.d(TAG, "User present");
                mode.checkHome(true);
            } else if ("homekey".equals(intent.getStringExtra("reason")) && allowed()) {
                lastHomeKey = SystemClock.uptimeMillis();
                // A second physical press is a new request, unlike repeated window notifications.
                if (SystemClock.uptimeMillis() - lastStart >= 180) awaitingTarget = false;
                transition.begin();
            }
        }
    };

    @Override protected void onServiceConnected() {
        stats(this); // Start the small preferences read before the first redirect.
        configureTarget();
        if (mode == null) mode = new ShizukuMode(this);
        mode.start();
        RedirectTile.prefs(this).registerOnSharedPreferenceChangeListener(changed);
        if (!listening) {
            IntentFilter filter = new IntentFilter(Intent.ACTION_CLOSE_SYSTEM_DIALOGS);
            filter.addAction(Intent.ACTION_SCREEN_OFF);
            filter.addAction(Intent.ACTION_USER_PRESENT);
            registerReceiver(homeKey, filter, Context.RECEIVER_NOT_EXPORTED);
            listening = true;
        }
    }

    private boolean allowed() {
        return launch != null && !RedirectTile.paused(this) && screenEnabled()
                && getSystemService(PowerManager.class).isInteractive()
                && !getSystemService(KeyguardManager.class).isKeyguardLocked() && stock(this);
    }

    @Override public void onConfigurationChanged(Configuration config) {
        super.onConfigurationChanged(config);
        transition.clear();
    }

    @Override public void onDestroy() {
        main.removeCallbacks(confirmSettledHome);
        if (mode != null) mode.stop();
        if (listening) unregisterReceiver(homeKey);
        RedirectTile.prefs(this).unregisterOnSharedPreferenceChangeListener(changed);
        transition.clear();
        super.onDestroy();
    }

    private boolean screenEnabled() {
        Display d = getSystemService(DisplayManager.class).getDisplay(Display.DEFAULT_DISPLAY);
        if (d == null || d.getState() != Display.STATE_ON) return false;
        boolean large = createDisplayContext(d).getResources().getConfiguration().smallestScreenWidthDp >= 600;
        return RedirectTile.prefs(this).getBoolean(large ? "inner" : "cover", true);
    }

    static boolean stock(Context c) {
        ResolveInfo r = c.getPackageManager().resolveActivity(
                new Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_HOME), 0);
        return r != null && ONE.equals(r.activityInfo.packageName);
    }

    @Override public void onAccessibilityEvent(AccessibilityEvent e) {
        if (e.getEventType() != AccessibilityEvent.TYPE_WINDOW_STATE_CHANGED
                || e.getDisplayId() != Display.DEFAULT_DISPLAY) return;
        if (target != null && target.getPackageName().equals(String.valueOf(e.getPackageName()))) {
            if (!awaitingTarget || e.getEventTime() < lastStart) return;
            awaitingTarget = false;
            transition.onDestination();
            // The launcher can emit several window events. Only the first timely
            // acknowledgement of our own launch request consumes the pending flag.
            if (e.getEventTime() - lastStart <= 5000L) {
                stats(this).edit().putLong("redirects", redirects(this) + 1).apply();
                Log.d(TAG, "Target event after " + (e.getEventTime() - lastStart) + " ms");
            }
            return;
        }
        if (!ONE.equals(String.valueOf(e.getPackageName()))) return;
        String name = String.valueOf(e.getClassName());
        if (!HOME_CLASS.equals(name) || SystemClock.uptimeMillis() - e.getEventTime() > 1000) return;
        // Samsung can deliver a stale One UI window event well after Square
        // resumed. When the helper is ready, require a fresh foreground check.
        if (!mode.checkHome(false)) requestHome("accessibility");
    }

    void watchHome(int reason) {
        // Creating a new task can put the Home task in front for a single
        // frame. Without an explicit Home press, wait for the stack to settle
        // and re-read it instead of launching over the app being opened.
        if (reason == ITaskWatch.TASK && SystemClock.uptimeMillis() - lastHomeKey > 350) {
            if (!main.hasCallbacks(confirmSettledHome)) main.postDelayed(confirmSettledHome, 100);
            return;
        }
        requestHome(switch (reason) {
            case ITaskWatch.UNLOCK -> "Shizuku unlock";
            case ITaskWatch.CONFIRMED -> "accessibility confirmed";
            default -> "Shizuku task";
        });
    }

    private void requestHome(String source) {
        long now = SystemClock.uptimeMillis();
        if (now - lastStart < (awaitingTarget ? 1500 : 180)) {
            Log.d(TAG, source + " duplicate +" + (now - lastStart) + " ms");
            return;
        }
        if (!allowed()) return;
        main.removeCallbacks(confirmSettledHome);
        lastStart = now;
        awaitingTarget = true;
        transition.begin();
        try {
            startActivity(launch, ActivityOptions.makeCustomAnimation(this, 0, 0).toBundle());
            Log.i(TAG, "Requested selected launcher via " + source);
        } catch (RuntimeException ex) {
            awaitingTarget = false;
            transition.clear();
            Log.w(TAG, "Could not open launcher", ex);
        }
    }

    @Override public void onInterrupt() { transition.clear(); }
}
