package android.app;

import java.util.List;

// Compile-only framework surface used by the Shizuku user service.
public class ActivityTaskManager {
    public static native ActivityTaskManager getInstance();
    public native void registerTaskStackListener(TaskStackListener listener);
    public native void unregisterTaskStackListener(TaskStackListener listener);
    public native List<ActivityManager.RunningTaskInfo> getTasks(
            int max, boolean filterVisibleRecents, boolean keepExtras, int displayId);
}
