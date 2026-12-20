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
    private boolean retried, counted;
    private int launchTicket, sequence;
    private long verifyUntil;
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
        if ("target".equals(key) || "paused".equals(key) || "editUntil".equals(key)
                || ShizukuMode.KEY.equals(key)) cancelChecks();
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
    private final Runnable confirmSettledHome = () -> mode.checkHome(0);
    private final Runnable verifyLaunch = this::verifyLaunch;

    // Square can emit an arrival event during a configuration relaunch even
    // when its activity finishes immediately. An event is not a focus check.
    private void verifyLaunch() {
        long now = SystemClock.uptimeMillis();
        if (now >= verifyUntil || launchTicket == 0 || !allowed()) return;
        if (mode.checkHome(launchTicket) && now - lastStart < 1500) {
            main.postAtTime(verifyLaunch, lastStart + 1600);
        }
    }
    // The launcher can come to the front well after USER_PRESENT, without
    // another window event. Probe only for a short time after waking.
    private static final int[] WAKE_TIMES = {180, 450, 760, 1200, 1950, 3000};
    private int wakeCycle, nextProbe;
    private long wakeStart, wakeUntil, lastProbe;
    private final Runnable probe = this::probeWake;

    private void cancelChecks() {
        main.removeCallbacks(verifyLaunch);
        launchTicket = 0;
        verifyUntil = 0;
        cancelWakeChecks();
    }

    private void cancelWakeChecks() {
        main.removeCallbacks(probe);
        main.removeCallbacks(confirmSettledHome);
        wakeUntil = 0;
        wakeCycle = wakeCycle == Integer.MAX_VALUE ? 1 : wakeCycle + 1;
    }

    private void startWakeChecks() {
        if (!RedirectTile.prefs(this).getBoolean(ShizukuMode.KEY, false)
                || RedirectTile.paused(this) || launch == null) return;
        mode.reconnectIfNeeded();
        long now = SystemClock.uptimeMillis();
        if (now < wakeUntil && now - wakeStart < 350) return;
        cancelWakeChecks();
        wakeStart = now;
        wakeUntil = now + WAKE_TIMES[WAKE_TIMES.length - 1] + 350;
        lastProbe = now;
        nextProbe = 0;
        main.postAtTime(probe, now + WAKE_TIMES[0]);
        Log.d(TAG, "Wake checks started");
    }

    private void probeWake() {
        long now = SystemClock.uptimeMillis();
        if (now >= wakeUntil) return;
        checkWakeHome(now);
        while (nextProbe < WAKE_TIMES.length && wakeStart + WAKE_TIMES[nextProbe] <= now) nextProbe++;
        if (nextProbe < WAKE_TIMES.length) {
            main.postAtTime(probe, wakeStart + WAKE_TIMES[nextProbe]);
        }
    }

    private void checkWakeHome(long now) {
        if (now - lastProbe < 150) return;
        if (getSystemService(PowerManager.class).isInteractive()
                && !getSystemService(KeyguardManager.class).isKeyguardLocked()
                && screenEnabled()) {
            if (nextProbe == 0 || nextProbe == 3) mode.reconnectIfNeeded();
            lastProbe = now;
            mode.checkHome(wakeCycle);
        }
    }
    private boolean listening;
    private final BroadcastReceiver homeKey = new BroadcastReceiver() {
        @Override public void onReceive(Context context, Intent intent) {
            if (Intent.ACTION_SCREEN_OFF.equals(intent.getAction())) {
                cancelChecks();
                lastHomeKey = 0;
                awaitingTarget = false;
                transition.clear();
            } else if (Intent.ACTION_SCREEN_ON.equals(intent.getAction())
                    || Intent.ACTION_USER_PRESENT.equals(intent.getAction())) {
                startWakeChecks();
            } else if ("homekey".equals(intent.getStringExtra("reason")) && allowed()) {
                mode.reconnectIfNeeded();
                lastHomeKey = SystemClock.uptimeMillis();
                // A second physical press is a new request, unlike repeated window notifications.
                if (lastHomeKey - lastStart >= 180) {
                    cancelChecks();
                    awaitingTarget = false;
                    main.postDelayed(confirmSettledHome, 120);
                }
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
            filter.addAction(Intent.ACTION_SCREEN_ON);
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
        cancelChecks();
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
            if (!counted && e.getEventTime() - lastStart <= 5000L) {
                counted = true;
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
        if (!mode.checkHome(0)) {
            // Without a helper, only a *new* One UI Home event can retry.
            // Never replay a cached event or launch from an unlock timer.
            long elapsed = e.getEventTime() - lastStart;
            if (awaitingTarget && !retried && elapsed >= 250 && elapsed < 1500
                    && SystemClock.uptimeMillis() - e.getEventTime() < 150) {
                launchHome("new Home event after bounce", true);
            } else {
                requestHome("accessibility");
            }
        }
    }

    void watchHome(int reason, int cycle) {
        if (reason == ITaskWatch.UNLOCK) {
            startWakeChecks();
            return;
        }
        if (reason == ITaskWatch.SETTLED_HOME) {
            if (cycle < 0 && cycle == launchTicket && !retried
                    && SystemClock.uptimeMillis() < verifyUntil) {
                launchHome("verified return to One UI", true);
            } else if (cycle == wakeCycle && SystemClock.uptimeMillis() < wakeUntil) {
                requestHome("settled One UI after wake");
            }
            return;
        }
        // During restoration, an ordinary event must not bypass the second
        // foreground check. An explicit Home key ends the wake window.
        long now = SystemClock.uptimeMillis();
        // During the original debounce interval only a paired check can retry.
        // A deliberate Home press clears this guard in the receiver.
        if (now < verifyUntil && now - lastStart < 1500) return;
        if (now < wakeUntil && nextProbe < WAKE_TIMES.length) {
            checkWakeHome(now);
            return;
        }
        // Creating a new task can put the Home task in front for a single
        // frame. Without an explicit Home press, wait for the stack to settle
        // and re-read it instead of launching over the app being opened.
        if (reason == ITaskWatch.TASK && SystemClock.uptimeMillis() - lastHomeKey > 350) {
            if (!main.hasCallbacks(confirmSettledHome)) main.postDelayed(confirmSettledHome, 100);
            return;
        }
        requestHome(reason == ITaskWatch.CONFIRMED ? "accessibility confirmed" : "Shizuku task");
    }

    private void requestHome(String source) {
        long now = SystemClock.uptimeMillis();
        if (now - lastStart < (awaitingTarget ? 1500 : 180)) {
            Log.d(TAG, source + " duplicate +" + (now - lastStart) + " ms");
            return;
        }
        launchHome(source, false);
    }

    private void launchHome(String source, boolean retry) {
        if (!allowed()) return;
        cancelChecks();
        lastStart = SystemClock.uptimeMillis();
        sequence = sequence == Integer.MIN_VALUE ? -1 : sequence - 1;
        launchTicket = sequence;
        retried = retry;
        if (!retry) counted = false;
        awaitingTarget = true;
        transition.begin();
        try {
            startActivity(launch, ActivityOptions.makeCustomAnimation(this, 0, 0).toBundle());
            if (mode.active()) {
                verifyUntil = lastStart + 4500;
                if (!retry) main.postDelayed(verifyLaunch, 650);
            }
            Log.i(TAG, "Requested selected launcher via " + source);
        } catch (RuntimeException ex) {
            awaitingTarget = false;
            transition.clear();
            Log.w(TAG, "Could not open launcher", ex);
        }
    }

    @Override public void onInterrupt() { transition.clear(); }
}
