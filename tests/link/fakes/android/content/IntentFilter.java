package android.content;

import android.bluetooth.BluetoothAdapter;

public final class IntentFilter {
    public IntentFilter(String action) {
        assert BluetoothAdapter.ACTION_STATE_CHANGED.equals(action);
    }
}
