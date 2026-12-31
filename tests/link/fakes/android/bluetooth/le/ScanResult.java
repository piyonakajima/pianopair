package android.bluetooth.le;

import android.bluetooth.BluetoothDevice;

public final class ScanResult {
    private final BluetoothDevice device;

    public ScanResult(String address) {
        device = new BluetoothDevice(address);
    }

    public BluetoothDevice getDevice() {
        return device;
    }
}
