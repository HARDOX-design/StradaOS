package com.nforetek.bt.aidl;
public interface INfCallbackAvrcp {
    abstract class Stub extends android.os.Binder {
        static final int TRANSACTION_onAvrcpServiceReady = 1, TRANSACTION_onAvrcpStateChanged = 2, TRANSACTION_retAvrcp13ElementAttributesPlaying = 8,
            TRANSACTION_retAvrcp13PlayStatus = 9, TRANSACTION_onAvrcp13EventPlaybackStatusChanged = 12, TRANSACTION_onAvrcp13EventTrackChanged = 13,
            TRANSACTION_onAvrcp13EventPlaybackPosChanged = 16;
    }
}
