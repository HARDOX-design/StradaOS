package com.soling.autosdk.bt.music;
public interface IBTMusicManager {
    abstract class Stub extends android.os.Binder {
        static final int TRANSACTION_pause = 9, TRANSACTION_play = 10, TRANSACTION_prev = 11, TRANSACTION_next = 12, TRANSACTION_getBtMusicInfo = 25,
            TRANSACTION_registerBTMusicListener = 27, TRANSACTION_unregisterBTMusicListener = 28, TRANSACTION_getA2dpConnectionState = 31,
            TRANSACTION_getAvrcp13GetPlayStatus = 36;
    }
}
