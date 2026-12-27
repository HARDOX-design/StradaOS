package com.soling.autosdk.bt.music;
public interface IBTMusicListener {
    abstract class Stub extends android.os.Binder {
        static final int TRANSACTION_onPlaybackStateChanged = 2, TRANSACTION_onTrackProgress = 3, TRANSACTION_syncBtMusicInfo = 4, TRANSACTION_onA2dpStateChanged = 5;
    }
}
