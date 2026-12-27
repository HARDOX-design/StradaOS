package com.nforetek.bt.aidl;
public interface INfCommandAvrcp {
    abstract class Stub extends android.os.Binder {
        static final int TRANSACTION_registerAvrcpCallback = 2, TRANSACTION_unregisterAvrcpCallback = 3, TRANSACTION_getAvrcpConnectionState = 4,
            TRANSACTION_reqAvrcpPlay = 11, TRANSACTION_reqAvrcpPause = 13;
        static final int TRANSACTION_reqAvrcpForward = 14;
        static final int TRANSACTION_reqAvrcpBackward = 15, TRANSACTION_reqAvrcp13GetElementAttributesPlaying = 27, TRANSACTION_reqAvrcp13GetPlayStatus = 28;
    }
}
