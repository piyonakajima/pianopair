package android.media.midi;

public final class MidiDeviceInfo {
    private static int nextId;
    private final int id = ++nextId;

    public int getId() {
        return id;
    }

    public int getOutputPortCount() {
        return 1;
    }
}
