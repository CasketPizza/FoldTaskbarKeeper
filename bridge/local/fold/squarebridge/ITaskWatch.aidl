package local.fold.squarebridge;

import android.os.Messenger;

oneway interface ITaskWatch {
    const int READY = 1;
    const int TASK = 2;
    const int UNLOCK = 3;
    const int FAILED = 4;
    const int CONFIRMED = 5;
    void start(in Messenger events) = 0;
    void checkHome(boolean unlock) = 1;
    void destroy() = 16777114;
}
