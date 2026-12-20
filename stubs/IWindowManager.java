package android.view;

import android.os.RemoteException;
import com.android.internal.policy.IKeyguardLockedStateListener;

public interface IWindowManager {
    abstract class Stub {
        public static native IWindowManager asInterface(android.os.IBinder binder);
    }
    void addKeyguardLockedStateListener(IKeyguardLockedStateListener listener) throws RemoteException;
    void removeKeyguardLockedStateListener(IKeyguardLockedStateListener listener) throws RemoteException;
}
