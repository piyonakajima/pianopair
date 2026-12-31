package android.content;

import android.bluetooth.BluetoothAdapter;

public final class Intent {
    public String getAction() {
        return BluetoothAdapter.ACTION_STATE_CHANGED;
    }
}
