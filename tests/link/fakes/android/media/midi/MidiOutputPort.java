package android.media.midi;

import java.io.Closeable;

public final class MidiOutputPort implements Closeable {
    public boolean closed;
    public MidiReceiver receiver;

    public void connect(MidiReceiver r) {
        assert receiver == null && !closed;
        receiver = r;
    }

    public void disconnect(MidiReceiver r) {
        assert receiver == r;
        receiver = null;
    }

    @Override public void close() {
        assert receiver == null && !closed;
        closed = true;
    }
}
