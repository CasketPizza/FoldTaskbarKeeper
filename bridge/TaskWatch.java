package local.fold.squarebridge;

import android.app.ActivityManager.RunningTaskInfo;
import android.app.ActivityTaskManager;
import android.app.TaskInfo;
import android.app.TaskStackListener;
import android.content.ComponentName;
import android.os.Handler;
import android.os.Looper;
import android.os.Message;
import android.os.Messenger;
import android.os.RemoteException;
import android.os.ServiceManager;
import android.util.Log;
import android.view.Display;
import android.view.IWindowManager;
import com.android.internal.policy.IKeyguardLockedStateListener;
import java.lang.reflect.Field;
import java.util.List;

/**
 * Read-only Shizuku user service. Reports Home and unlock signals, never task
 * details. The normal app retains all launch decisions and starts the activity.
 */
public final class TaskWatch extends ITaskWatch.Stub {
    private final Handler main = new Handler(Looper.getMainLooper());
    private Messenger events;
    private ActivityTaskManager tasks;
    private Field user, focused;
    private IWindowManager windows;
    private IKeyguardLockedStateListener lockChanged;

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
    // A Shizuku user service does not have a normal application Context.
    // Register the read-only callback with WindowManager in the shell process.
    private void listenForUnlock() throws RemoteException {
        IKeyguardLockedStateListener listener = new IKeyguardLockedStateListener.Stub() {
            @Override public void onKeyguardLockedStateChanged(boolean locked) {
                if (!locked) main.post(() -> send(UNLOCK));
            }
        };
        // WindowManagerGlobal needs ApplicationSharedMemory, which isn't
        // initialized in Android 17's app_process. Use the service directly.
        windows = IWindowManager.Stub.asInterface(ServiceManager.getService("window"));
        windows.addKeyguardLockedStateListener(listener);
        lockChanged = listener;
        Log.d("KeeperWatch", "Listening for unlock");
    }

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
                focusedHome(); // Verify this firmware's task query before reporting ready.
                tasks.registerTaskStackListener(listener);
                try {
                    listenForUnlock();
                } catch (RemoteException | RuntimeException | LinkageError unavailable) {
                    // ACTION_USER_PRESENT also asks for a fresh check.
                    Log.d("KeeperWatch", "Using unlock broadcasts: " + unavailable);
                }
                send(READY);
            } catch (Exception | LinkageError unsupported) {
                send(FAILED);
            }
        });
    }

    private RunningTaskInfo focusedHome() throws IllegalAccessException {
        List<RunningTaskInfo> list = tasks.getTasks(1, false, false, Display.DEFAULT_DISPLAY);
        if (list.isEmpty()) return null;
        RunningTaskInfo top = list.get(0);
        return home(top.topActivity) && user.getInt(top) == 0 && focused.getBoolean(top) ? top : null;
    }

    @Override public void checkHome(int cycle) {
        main.post(() -> {
            if (cycle == 0) check(CONFIRMED);
            else checkSettledHome(cycle, -1);
        });
    }

    // A task can briefly rise behind the lock screen or during app restoration.
    // Require the same visible Home task twice; never send task data to the app.
    private void checkSettledHome(int cycle, int previousId) {
        try {
            RunningTaskInfo top = focusedHome();
            if (top == null || !top.isVisible() || top.taskId < 0) return;
            int id = top.taskId;
            if (previousId < 0) {
                main.postDelayed(() -> checkSettledHome(cycle, id), 180);
            } else if (id == previousId) {
                Log.d("KeeperWatch", "Confirmed visible One UI Home twice");
                send(SETTLED_HOME, cycle);
            }
        } catch (Exception | LinkageError unavailable) {
            send(FAILED);
        }
    }

    private void check(int reason) {
        try {
            if (tasks != null && focusedHome() != null) send(reason);
        } catch (Exception | LinkageError unavailable) {
            send(FAILED);
        }
    }

    private void send(int type) {
        send(type, 0);
    }

    private void send(int type, int cycle) {
        Message m = Message.obtain(null, type);
        m.arg1 = (int) android.os.SystemClock.uptimeMillis();
        m.arg2 = cycle;
        try { events.send(m); }
        catch (RemoteException gone) { destroy(); }
    }

    @Override public void destroy() {
        main.post(() -> {
            try {
                if (tasks != null) tasks.unregisterTaskStackListener(listener);
                if (lockChanged != null) {
                    windows.removeKeyguardLockedStateListener(lockChanged);
                }
            } catch (RemoteException | RuntimeException | LinkageError ignored) {
                // Binder death also releases the listeners.
            } finally {
                System.exit(0); // Only this non-daemon Shizuku helper process.
            }
        });
    }
}
