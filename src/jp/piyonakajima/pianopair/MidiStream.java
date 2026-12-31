package jp.piyonakajima.pianopair;

import java.util.Arrays;

/** MIDI 1.0 byte-stream decoder. Use one instance per input port. */
public final class MidiStream {
    public interface Sink {
        /** Each array is a complete, independently owned channel message. */
        void accept(byte[] channelMessage, long timestampNs);
    }

    private final Sink sink;
    private final byte[] pending = new byte[3];
    private int expected;
    private int used;
    private long startedNs;

    public MidiStream(Sink sink) {
        if (sink == null) throw new NullPointerException("sink");
        this.sink = sink;
    }

    /** Discard partial messages and running status on a flush or port change. */
    public synchronized void reset() {
        expected = 0;
        used = 0;
    }

    /** Timestamp each message at its first byte, even across input chunks. */
    public synchronized void feed(byte[] bytes, long timestampNs) {
        for (byte value : bytes) {
            int b = value & 0xff;
            if (b >= 0xf8) continue; // Real-time bytes may interrupt any message.
            if (b >= 0xf0) {
                // System common and SysEx cancel running status. Discard their
                // data until a channel status arrives, even if EOX was lost.
                reset();
                continue;
            }
            if (b >= 0x80) {
                // Program change and channel pressure take only one data byte.
                expected = (b >= 0xc0 && b < 0xe0) ? 2 : 3;
                pending[0] = value;
                used = 1;
                startedNs = timestampNs;
                continue;
            }
            if (expected == 0) continue;
            if (used == 0) {
                // Running status reuses the last channel status in pending[0].
                used = 1;
                startedNs = timestampNs;
            }
            pending[used++] = value;
            if (used == expected) {
                used = 0;
                sink.accept(Arrays.copyOf(pending, expected), startedNs);
            }
        }
    }
}
