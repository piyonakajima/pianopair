package android.media.midi;

import android.bluetooth.BluetoothDevice;
import android.os.Build;
import android.os.Handler;
import java.util.concurrent.Executor;

public final class MidiManager {
    public static final int TRANSPORT_MIDI_BYTE_STREAM = 1;

    public abstract static class DeviceCallback {
        public abstract void onDeviceRemoved(MidiDeviceInfo info);
    }

    public interface OnDeviceOpenedListener {
        void onDeviceOpened(MidiDevice device);
    }

    public DeviceCallback callback;
    public OnDeviceOpenedListener pending;
    private Executor worker;

    public void registerDeviceCallback(int type, Executor executor, DeviceCallback changes) {
        assert Build.VERSION.SDK_INT >= 33 && type == TRANSPORT_MIDI_BYTE_STREAM;
        register(changes, executor);
    }

    public void registerDeviceCallback(DeviceCallback changes, Handler h) {
        assert Build.VERSION.SDK_INT < 33;
        register(changes, h::post);
    }

    private void register(DeviceCallback changes, Executor executor) {
        assert callback == null;
        callback = changes;
        worker = executor;
    }

    public void unregisterDeviceCallback(DeviceCallback changes) {
        assert changes == callback;
        callback = null;
    }

    public void openBluetoothDevice(BluetoothDevice target, OnDeviceOpenedListener listener,
                                    Handler handler) {
        pending = listener;
    }

    public void removed(MidiDeviceInfo info) {
        DeviceCallback changes = callback;
        worker.execute(() -> changes.onDeviceRemoved(info));
    }
}
