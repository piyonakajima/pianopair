package android.bluetooth.le;

import android.os.ParcelUuid;

public final class ScanFilter {
    String address;
    ParcelUuid service;

    public static final class Builder {
        private final ScanFilter filter = new ScanFilter();

        public Builder setDeviceAddress(String address) {
            filter.address = address;
            return this;
        }

        public Builder setServiceUuid(ParcelUuid service) {
            filter.service = service;
            return this;
        }

        public ScanFilter build() {
            return filter;
        }
    }
}
