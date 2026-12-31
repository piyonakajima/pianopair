package android.bluetooth.le;

import java.util.List;

public abstract class ScanCallback {
    public abstract void onScanResult(int type, ScanResult result);
    public abstract void onScanFailed(int code);
    public abstract void onBatchScanResults(List<ScanResult> results);
}
