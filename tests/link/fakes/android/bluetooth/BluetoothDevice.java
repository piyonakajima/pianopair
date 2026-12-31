package android.bluetooth;

public final class BluetoothDevice {
    private final String address;

    public BluetoothDevice(String address) {
        this.address = address;
    }

    public String getAddress() {
        return address;
    }
}
