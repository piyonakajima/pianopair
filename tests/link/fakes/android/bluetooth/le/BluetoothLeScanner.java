package android.bluetooth.le;

import java.util.List;

public final class BluetoothLeScanner {
    public ScanCallback callback;
    public String address;
    public int starts;

    public void startScan(List<ScanFilter> filters, ScanSettings settings, ScanCallback scan) {
        assert callback == null : "overlapping scans";
        assert filters.size() == 2;
        address = filters.get(0).address;
        assert filters.get(1).service.uuid.toString().equals("03b80e5a-ede8-4b33-a751-6ce34ec4c700");
        callback = scan;
        starts++;
    }

    public void stopScan(ScanCallback scan) {
        assert callback == scan;
        callback = null;
    }

    public void found(String address) {
        callback.onScanResult(1, new ScanResult(address));
    }
}
