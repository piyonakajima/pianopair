package android.bluetooth;

public final class BluetoothManager {
    public boolean connected, denied;
    public final BluetoothAdapter adapter = new BluetoothAdapter();

    public BluetoothAdapter getAdapter() {
        return adapter;
    }

    public int getConnectionState(BluetoothDevice device, int profile) {
        assert profile == BluetoothProfile.GATT;
        if (denied) throw new SecurityException();
        return connected ? BluetoothProfile.STATE_CONNECTED : 0;
    }
}
