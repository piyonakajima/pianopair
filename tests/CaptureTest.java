package jp.piyonakajima.pianopair;

import java.io.File;
import java.io.IOException;
import java.io.RandomAccessFile;
import java.nio.file.Files;
import java.util.Arrays;

/** Storage and timing checks for one synthetic key. No Android runtime required. */
public final class CaptureTest {
    private static final long WALL_MS = 1_800_000_000_000L;
    private static final long BASE_NS = 5_000_000_000L;
    private static final int KEY = 42;

    private static void check(boolean condition, String reason) {
        if (!condition) throw new AssertionError(reason);
    }

    private static void send(Capture c, long ms, int... fields) {
        byte[] data = new byte[fields.length];
        for (int i = 0; i < fields.length; i++) data[i] = (byte) fields[i];
        c.receive(data, BASE_NS + ms * 1_000_000L, ms, WALL_MS + ms);
    }

    private static void firstAttack(File dir) throws IOException {
        Capture c = new Capture(dir);
        send(c, 1, 0x90, KEY, 0);
        send(c, 2, 0x80, KEY, 77);
        send(c, 3, 0xc0, 1);
        send(c, 4, 0xb0, 64, 127);
        check(!c.running() && c.pedalDown() && !c.due(99_000, 5), "non-attack started a take");
        check(dir.listFiles().length == 0, "an empty take was written");

        send(c, 20, 0x90, KEY, 5);
        check(c.count() == 1 && c.started() == WALL_MS + 20 && c.keys()[KEY], "first key");
        check(!c.journalFailed, "unexpected journal failure");
        File[] files = dir.listFiles();
        check(files.length == 1, "journal was not opened on the first attack");
        Capture.Take live = Capture.Take.read(files[0]);
        check(live.events.size() == 3 && live.notes == 1, "unflushed first event");
        check(Arrays.equals(live.events.get(0).data, new byte[] {(byte) 0xb0, 64, 127}),
                "pedal state lost");
        check(live.events.get(1).data[0] == (byte) 0xc0, "program state lost");
        check(live.events.get(2).us == 0, "first attack must start at zero");

        send(c, 80, 0x90, KEY, 0);
        check(!c.keys()[KEY] && c.holding() && !c.due(6_000, 5), "damper released too early");
        send(c, 120, 0xb0, 64, 63);
        send(c, 140, 0xb0, 1, 22); // unrelated continuous controller
        check(!c.holding() && !c.due(5_119, 5) && c.due(5_120, 5), "idle threshold");
        Capture.Take take = c.finish(BASE_NS + 5_120_000_000L);
        check(!c.running() && c.finish(0) == null, "finish must be idempotent");
        Capture.Take disk = Capture.Take.read(take.path);
        check(disk.notes == 1 && disk.time == WALL_MS + 20 && disk.end == 120_000,
                "completed journal retained idle tail or lost timestamps");
        check(disk.events.size() == take.events.size(), "journal event count");
        for (int i = 0; i < take.events.size(); i++) {
            MidiFiles.Event a = disk.events.get(i), b = take.events.get(i);
            check(a.us == b.us && Arrays.equals(a.data, b.data), "event mismatch at " + i);
        }

        // Simulate a process dying while writing the last controller message.
        try (RandomAccessFile file = new RandomAccessFile(take.path, "rw")) {
            file.setLength(file.length() - 9 - 1); // no end marker, one payload byte missing
        }
        Capture.Take partial = Capture.Take.read(take.path);
        check(partial.notes == 1 && partial.events.size() == take.events.size() - 1,
                "truncated event was not discarded cleanly");
        check(partial.end >= partial.events.get(partial.events.size() - 1).us, "recovered time");
    }

    private static void heldNotes(File dir) {
        Capture c = new Capture(dir);
        send(c, 0, 0x90, KEY, 5);
        send(c, 1, 0x91, KEY, 5);
        send(c, 2, 0xb0, 123, 0);
        check(c.keys()[KEY] && c.count() == 2, "all notes off must affect only its own channel");
        send(c, 3, 0x81, KEY, 0);
        check(!c.holding(), "key still held after release");
        send(c, 10, 0x90, KEY, 5);
        check(!c.due(120_009, 5) && c.due(120_010, 5), "lost key-up timeout");
        check(!c.due(120_010, 180), "custom gap should override safety timeout");
        Capture.Take result = c.finish(BASE_NS + 120_010_000_000L);
        check(result.end == 120_010_000 && !c.holding(), "held-key end time or state");
    }

    private static void failedJournal(File dir) throws IOException {
        File notDirectory = File.createTempFile("blocked", ".tmp", dir);
        Capture c = new Capture(notDirectory);
        send(c, 10, 0x90, KEY, 12);
        check(c.running() && c.journalFailed, "journal failure did not surface");
        send(c, 20, 0x80, KEY, 0);
        Capture.Take take = c.finish(BASE_NS + 25_000_000L);
        check(take.notes == 1 && take.events.size() == 2, "in-memory fallback failed");
    }

    private static void channelMode(File dir) {
        for (int cc : new int[] {120, 123, 124, 125, 126, 127}) {
            Capture c = new Capture(dir);
            send(c, 1, 0x95, KEY, 12);
            send(c, 2, 0x95, KEY, 12);
            send(c, 5, 0xb5, cc, 0);
            check(!c.keys()[KEY] && !c.holding(), "stuck key after CC" + cc);
            check(!c.due(5_004, 5) && c.due(5_005, 5), "gap after CC" + cc);
            c.finish(BASE_NS + 10_000_000L);
        }
        Capture c = new Capture(dir);
        send(c, 1, 0xe0, 7, 11);
        send(c, 2, 0xb0, 64, 127);
        send(c, 3, 0xe1, 1, 4);
        send(c, 4, 0xb0, 121, 0);
        check(!c.pedalDown(), "CC121 did not reset sustain");
        send(c, 5, 0x90, KEY, 10);
        Capture.Take take = c.finish(BASE_NS + 10_000_000L);
        check(take.events.size() == 2 && take.events.get(0).data[0] == (byte) 0xe1,
                "pitch reset must be channel-specific");
    }

    public static void main(String[] args) throws Exception {
        File dir = Files.createTempDirectory("pianopair-capture-").toFile();
        try {
            firstAttack(dir);
            heldNotes(dir);
            channelMode(dir);
            failedJournal(dir);
            System.out.println("CaptureTest passed");
        } finally {
            for (File file : dir.listFiles()) Files.delete(file.toPath());
            Files.delete(dir.toPath());
        }
    }
}
