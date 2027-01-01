package com.car.ipc;
/** Los números de com.car.service (ROTISS, #179). */
public interface IRemote {
    abstract class Stub extends android.os.Binder {
        static final int TRANSACTION_cmd = 1, TRANSACTION_get = 2, TRANSACTION_register = 3, TRANSACTION_unregister = 4;
    }
}
