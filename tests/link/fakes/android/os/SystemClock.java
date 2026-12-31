package android.os;

public final class SystemClock {
    static long now = 1_000;

    public static long elapsedRealtime() {
        return now;
    }
}
