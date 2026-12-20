package local.fold.squarebridge;

import android.os.Messenger;

oneway interface ITaskWatch {
    const int READY = 1;
    const int TASK = 2;
    const int UNLOCK = 3;
    const int FAILED = 4;
    const int CONFIRMED = 5;
    const int SETTLED_HOME = 6;
    void start(in Messenger events) = 0;
    // Zero: immediate check. Positive: wake cycle. Negative: post-launch check.
    void checkHome(int cycle) = 1;
    void destroy() = 16777114;
}
