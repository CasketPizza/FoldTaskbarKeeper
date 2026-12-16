package android.app;

// Compile-only signatures. Android supplies the Binder implementation in the shell process.
public abstract class TaskStackListener {
    public void onTaskMovedToFront(ActivityManager.RunningTaskInfo task) {}
    public void onTaskFocusChanged(int taskId, boolean focused) {}
}
