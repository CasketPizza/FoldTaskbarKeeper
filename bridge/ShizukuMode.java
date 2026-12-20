package local.fold.squarebridge;

import android.content.ComponentName;
import android.content.Context;
import android.content.ServiceConnection;
import android.content.pm.PackageManager;
import android.os.Handler;
import android.os.IBinder;
import android.os.Looper;
import android.os.Messenger;
import android.os.RemoteException;
import android.os.SystemClock;
import android.util.Log;
import android.widget.Toast;
import rikka.shizuku.Shizuku;

/** Optional faster Home signals. Accessibility stays connected as a fallback. */
final class ShizukuMode {
    static final String KEY = "shizuku";
    private static final String TAG = "KeeperWatch";
    private static final int REQUEST = 817, SHELL = 2000;
    private static final String FALLBACK = "Shizuku unavailable. Using Accessibility.";
    private static String status = FALLBACK;
    static Runnable panelChanged;

    static String status() { return status; }

    private static void report(String message) {
        status = message;
        Log.i(TAG, message);
        if (panelChanged != null) panelChanged.run();
    }

    private static boolean supported() {
        return Shizuku.pingBinder() && Shizuku.getVersion() >= 13 && Shizuku.getUid() == SHELL
                && android.os.Process.myUserHandle().equals(android.os.UserHandle.getUserHandleForUid(SHELL));
    }

    private static boolean granted() {
        return Shizuku.checkSelfPermission() == PackageManager.PERMISSION_GRANTED;
    }

    static void enable(Context context) {
        Context app = context.getApplicationContext();
        String problem = "Start Shizuku in ADB mode first (v13+, main user).";
        try {
            if (supported()) {
                if (granted()) {
                    RedirectTile.prefs(app).edit().putBoolean(KEY, true).apply();
                    return;
                }
                if (!Shizuku.shouldShowRequestPermissionRationale()) {
                    Shizuku.requestPermission(REQUEST);
                    return;
                }
                problem = "Allow Fold Taskbar Keeper in Shizuku’s Authorized applications.";
            }
        } catch (RuntimeException unavailable) {
            Log.w(TAG, "Permission request unavailable", unavailable);
        }
        Toast.makeText(app, problem, Toast.LENGTH_LONG).show();
    }

    private final HomeBridge service;
    private final Handler main = new Handler(Looper.getMainLooper());
    private final Shizuku.UserServiceArgs args;
    private ServiceConnection connection;
    private ITaskWatch watch;
    private boolean listening, ready;

    ShizukuMode(HomeBridge service) {
        this.service = service;
        args = new Shizuku.UserServiceArgs(new ComponentName(service,
                service.getPackageName() + ".TaskWatch"))
                .daemon(false).processNameSuffix("home_watch").version(17);
    }

    private final Shizuku.OnBinderReceivedListener received = this::refresh;
    private final Shizuku.OnBinderDeadListener dead = () -> disconnect(false);
    private final Shizuku.OnRequestPermissionResultListener permission = this::permissionResult;

    private void permissionResult(int request, int result) {
        if (request != REQUEST || !listening) return;
        if (result == PackageManager.PERMISSION_GRANTED) {
            RedirectTile.prefs(service).edit().putBoolean(KEY, true).apply();
        } else {
            Toast.makeText(service, "Using Accessibility only", Toast.LENGTH_SHORT).show();
        }
        if (panelChanged != null) panelChanged.run();
    }

    void start() {
        if (listening) return;
        listening = true;
        Shizuku.addBinderReceivedListener(received, main);
        Shizuku.addBinderDeadListener(dead, main);
        Shizuku.addRequestPermissionResultListener(permission, main);
        refresh();
    }

    void stop() {
        listening = false;
        Shizuku.removeBinderReceivedListener(received);
        Shizuku.removeBinderDeadListener(dead);
        Shizuku.removeRequestPermissionResultListener(permission);
        disconnect(true);
    }

    private boolean enabled() {
        return listening && RedirectTile.prefs(service).getBoolean(KEY, false);
    }

    private final Runnable timeout = () -> {
        Log.w(TAG, "Helper connection timed out");
        disconnect(true);
    };

    // Android can suspend the helper during a bind while the phone is asleep.
    // Retry on user activity, not on a permanent background timer.
    void reconnectIfNeeded() {
        if (enabled() && connection == null && Shizuku.pingBinder()) refresh();
    }

    boolean active() { return enabled() && ready && watch != null; }

    void refresh() {
        if (!enabled()) {
            disconnect(true);
            if (panelChanged != null) panelChanged.run();
            return;
        }
        if (connection != null) return;
        try {
            if (!supported() || !granted()) {
                report(FALLBACK);
                return;
            }
            report("Connecting to Shizuku…");
            connection = new ServiceConnection() {
                @Override public void onServiceConnected(ComponentName name, IBinder binder) {
                    if (connection != this || !enabled()) return;
                    watch = ITaskWatch.Stub.asInterface(binder);
                    Messenger events = new Messenger(new Handler(main.getLooper(), message -> {
                        if (connection != this || message.sendingUid != SHELL || !enabled()) return true;
                        switch (message.what) {
                            case ITaskWatch.READY:
                                ready = true;
                                main.removeCallbacks(timeout);
                                report("Shizuku active · Accessibility fallback");
                                break;
                            case ITaskWatch.FAILED:
                                disconnect(true);
                                break;
                            case ITaskWatch.TASK:
                            case ITaskWatch.UNLOCK:
                            case ITaskWatch.CONFIRMED:
                            case ITaskWatch.SETTLED_HOME:
                                int age = (int) SystemClock.uptimeMillis() - message.arg1;
                                if (age >= 0 && age < (message.what == ITaskWatch.SETTLED_HOME ? 80 : 350)) {
                                    service.watchHome(message.what, message.arg2);
                                }
                                break;
                        }
                        return true;
                    }));
                    try { watch.start(events); }
                    catch (RemoteException failure) { disconnect(true); }
                }
                @Override public void onServiceDisconnected(ComponentName name) {
                    if (connection == this) disconnect(false);
                }
            };
            main.postDelayed(timeout, 7000);
            Shizuku.bindUserService(args, connection);
        } catch (RuntimeException unavailable) {
            Log.w(TAG, "Watch unavailable", unavailable);
            disconnect(true);
        }
    }

    boolean checkHome(int cycle) {
        if (!active()) return false;
        try {
            watch.checkHome(cycle);
            return true;
        }
        catch (RemoteException failure) { disconnect(true); }
        return false;
    }

    private void disconnect(boolean remove) {
        main.removeCallbacks(timeout);
        ServiceConnection old = connection;
        connection = null;
        ready = false;
        watch = null;
        if (old != null && remove && Shizuku.pingBinder()) {
            try { Shizuku.unbindUserService(args, old, true); }
            catch (RuntimeException unavailable) { Log.w(TAG, "Already disconnected", unavailable); }
        }
        if (old != null || enabled()) report(FALLBACK);
    }
}
