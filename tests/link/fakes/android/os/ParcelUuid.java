package android.os;

import java.util.UUID;

public final class ParcelUuid {
    public final UUID uuid;

    private ParcelUuid(String value) {
        uuid = UUID.fromString(value);
    }

    public static ParcelUuid fromString(String value) {
        return new ParcelUuid(value);
    }
}
