package com.android.internal.policy;

// Compile only: the Shizuku process uses the system's listener Binder stub.
public interface IKeyguardLockedStateListener {
    void onKeyguardLockedStateChanged(boolean locked);
    abstract class Stub implements IKeyguardLockedStateListener {}
}
