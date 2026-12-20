package android.os;

// Compile-only platform API for the Shizuku service.
public class ServiceManager {
    public static native IBinder getService(String name);
}
