package local.fold.squarebridge;

import android.app.ActivityManager.RunningTaskInfo;
import android.app.ActivityTaskManager;
import android.app.KeyguardManager;
import android.app.TaskInfo;
import android.app.TaskStackListener;
import android.content.ComponentName;
import android.content.Context;
import android.os.Handler;
import android.os.Looper;
import android.os.Message;
import android.os.Messenger;
import android.os.RemoteException;
import android.view.Display;
import java.lang.reflect.Field;
import java.util.List;

/**
 * Read-only Shizuku user service. Only a Home indication crosses the process
 * boundary. The normal app retains all launch decisions and starts the activity.
 */
public final class TaskWatch extends ITaskWatch.Stub {
    private final Handler main = new Handler(Looper.getMainLooper());
    private final Context context;
    private Messenger events;
    private ActivityTaskManager tasks;
    private Field user, focused;
    private KeyguardManager keyguard;

    public TaskWatch(Context context) { this.context = context; }

    private static boolean home(ComponentName top) {
        return top != null && Targets.ONE.equals(top.getPackageName())
                && (top.getClassName().equals(Targets.ONE + ".activities.LauncherActivity")
                    || top.getClassName().equals(Targets.ONE + ".Launcher"));
    }

    private final TaskStackListener listener = new TaskStackListener() {
        @Override public void onTaskMovedToFront(RunningTaskInfo task) {
            if (task != null && home(task.topActivity)) scheduleTaskCheck();
        }
        @Override public void onTaskFocusChanged(int id, boolean active) {
            if (active) scheduleTaskCheck();
        }
    };
    private final Runnable taskCheck = () -> check(TASK);
    private void scheduleTaskCheck() {
        main.removeCallbacks(taskCheck);
        main.post(taskCheck);
    }
    private final KeyguardManager.KeyguardLockedStateListener lockChanged = locked -> {
        if (!locked) check(UNLOCK);
    };

    @Override public void start(Messenger callback) {
        main.post(() -> {
            events = callback;
            if (tasks != null) {
                send(READY);
                return;
            }
            try {
                callback.getBinder().linkToDeath(this::destroy, 0);
                user = TaskInfo.class.getField("userId");
                focused = TaskInfo.class.getField("isFocused");
                tasks = ActivityTaskManager.getInstance();
                topHome(); // Verify this firmware's task query before reporting ready.
                tasks.registerTaskStackListener(listener);
                try {
                    keyguard = context.getSystemService(KeyguardManager.class);
                    keyguard.addKeyguardLockedStateListener(main::post, lockChanged);
                } catch (RuntimeException | LinkageError unavailable) {
                    // ACTION_USER_PRESENT also asks for a fresh check.
                    keyguard = null;
                }
                send(READY);
            } catch (Exception | LinkageError unsupported) {
                send(FAILED);
            }
        });
    }

    private boolean topHome() throws IllegalAccessException {
        List<RunningTaskInfo> list = tasks.getTasks(1, false, false, Display.DEFAULT_DISPLAY);
        if (list.isEmpty()) return false;
        RunningTaskInfo top = list.get(0);
        return home(top.topActivity) && user.getInt(top) == 0 && focused.getBoolean(top);
    }

    @Override public void checkHome(boolean unlock) {
        main.post(() -> check(unlock ? UNLOCK : CONFIRMED));
    }

    private void check(int reason) {
        try {
            if (tasks != null && topHome()) send(reason);
        } catch (Exception | LinkageError unavailable) {
            send(FAILED);
        }
    }

    private void send(int type) {
        Message m = Message.obtain(null, type);
        m.arg1 = (int) android.os.SystemClock.uptimeMillis();
        try { events.send(m); }
        catch (RemoteException gone) { destroy(); }
    }

    @Override public void destroy() {
        main.post(() -> {
            try {
                if (tasks != null) tasks.unregisterTaskStackListener(listener);
                if (keyguard != null) keyguard.removeKeyguardLockedStateListener(lockChanged);
            } finally {
                System.exit(0); // Only this non-daemon Shizuku helper process.
            }
        });
    }
}
