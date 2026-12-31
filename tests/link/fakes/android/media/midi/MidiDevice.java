package android.media.midi;

import java.io.Closeable;

public final class MidiDevice implements Closeable {
    public boolean closed;
    public final MidiOutputPort port = new MidiOutputPort();
    public final MidiDeviceInfo info = new MidiDeviceInfo();

    public MidiDeviceInfo getInfo() {
        return info;
    }

    public MidiOutputPort openOutputPort(int i) {
        assert i == 0 && !closed;
        return port;
    }

    @Override public void close() {
        assert !closed;
        closed = true;
    }
}
