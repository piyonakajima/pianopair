package android.bluetooth.le;

public final class ScanSettings {
    public static final int SCAN_MODE_BALANCED = 1, SCAN_MODE_LOW_POWER = 0;

    public static final class Builder {
        public Builder setScanMode(int mode) {
            assert mode == SCAN_MODE_BALANCED || mode == SCAN_MODE_LOW_POWER;
            return this;
        }

        public ScanSettings build() {
            return new ScanSettings();
        }
    }
}
