package android.os;

public final class Looper {
    static Looper current;

    public static Looper myLooper() {
        return current;
    }
}
