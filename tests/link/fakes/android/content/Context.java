package android.content;

import android.bluetooth.BluetoothManager;
import android.media.midi.MidiManager;
import android.os.Build;
import android.os.Handler;

public final class Context {
    public static final int RECEIVER_EXPORTED = 2;
    public final MidiManager midi = new MidiManager();
    public final BluetoothManager bt = new BluetoothManager();
    public BroadcastReceiver receiver;
    private Handler handler;

    public Context getApplicationContext() {
        return this;
    }

    public <T> T getSystemService(Class<T> type) {
        return type.cast(type == MidiManager.class ? midi : bt);
    }

    public Intent registerReceiver(BroadcastReceiver r, IntentFilter f, String permission,
                                   Handler worker, int flags) {
        assert Build.VERSION.SDK_INT >= 33 && flags == RECEIVER_EXPORTED;
        return register(r, worker);
    }

    public Intent registerReceiver(BroadcastReceiver r, IntentFilter f, String permission,
                                   Handler worker) {
        assert Build.VERSION.SDK_INT < 33;
        return register(r, worker);
    }

    private Intent register(BroadcastReceiver r, Handler worker) {
        assert receiver == null;
        receiver = r;
        handler = worker;
        return null;
    }

    public void unregisterReceiver(BroadcastReceiver r) {
        assert receiver == r;
        receiver = null;
    }

    public void power(boolean on) {
        bt.adapter.enabled = on;
        bt.connected = false;
        handler.post(() -> receiver.onReceive(this, new Intent()));
        handler.drain();
    }
}
