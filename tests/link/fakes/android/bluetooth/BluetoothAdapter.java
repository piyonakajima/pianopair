package android.bluetooth;

import android.bluetooth.le.BluetoothLeScanner;

public final class BluetoothAdapter {
    public static final String ACTION_STATE_CHANGED = "adapter.state";
    public final BluetoothLeScanner scanner = new BluetoothLeScanner();
    public boolean enabled = true;

    public BluetoothLeScanner getBluetoothLeScanner() {
        return enabled ? scanner : null;
    }

    public boolean isEnabled() {
        return enabled;
    }

    public static boolean checkBluetoothAddress(String mac) {
        return mac.matches("([A-F0-9]{2}:){5}[A-F0-9]{2}");
    }

    public BluetoothDevice getRemoteDevice(String address) {
        assert checkBluetoothAddress(address);
        return new BluetoothDevice(address);
    }
}
