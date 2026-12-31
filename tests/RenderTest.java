package jp.piyonakajima.pianopair;

import java.io.ByteArrayInputStream;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.List;
import java.util.Random;
import javax.sound.midi.MetaMessage;
import javax.sound.midi.MidiEvent;
import javax.sound.midi.MidiSystem;
import javax.sound.midi.Sequence;
import javax.sound.midi.ShortMessage;
import javax.sound.midi.Track;
import jp.piyonakajima.pianopair.MidiFiles.Event;
import jp.piyonakajima.pianopair.MidiFiles.Result;

/** JVM tests only. All fixtures are synthetic timing pulses, not recorded music. */
public final class RenderTest {
    private static void check(boolean condition, String message) {
        if (!condition) throw new AssertionError(message);
    }

    private static Event e(long us, int... bytes) {
        byte[] data = new byte[bytes.length];
        for (int i = 0; i < bytes.length; i++) data[i] = (byte) bytes[i];
        return new Event(us, data);
    }

    private static List<Event> read(byte[] bytes) throws Exception {
        check(MidiSystem.getMidiFileFormat(new ByteArrayInputStream(bytes)).getType() == 0, "format");
        Sequence sequence = MidiSystem.getSequence(new ByteArrayInputStream(bytes));
        check(sequence.getDivisionType() == Sequence.PPQ && sequence.getTracks().length == 1, "track");
        Track track = sequence.getTracks()[0];
        ArrayList<Event> events = new ArrayList<>();
        int tempo = 0;
        boolean ended = false;
        for (int i = 0; i < track.size(); i++) {
            MidiEvent item = track.get(i);
            check(!ended, "data after EOT");
            if (item.getMessage() instanceof MetaMessage) {
                MetaMessage m = (MetaMessage) item.getMessage();
                if (m.getType() == 0x51) {
                    byte[] d = m.getData();
                    tempo = (d[0] & 255) * 65536 + (d[1] & 255) * 256 + (d[2] & 255);
                }
                if (m.getType() == 0x2f) ended = true;
            } else {
                check(item.getMessage() instanceof ShortMessage && tempo > 0, "channel message");
                long us = Math.round(item.getTick() * (double) tempo / sequence.getResolution());
                events.add(new Event(us, item.getMessage().getMessage()));
            }
        }
        check(tempo > 0 && ended, "tempo and end of track");
        return events;
    }

    private static void compare(List<Event> source, Result result) throws Exception {
        List<Event> raw = read(result.original), polished = read(result.polished);
        check(raw.size() >= source.size() && polished.size() == raw.size(), "dropped messages");
        for (int i = 0; i < raw.size(); ++i) {
            Event r = raw.get(i), p = polished.get(i);
            if (i < source.size()) {
                check(Arrays.equals(r.data, source.get(i).data), "raw changed message " + i);
                check(Math.abs(r.us - source.get(i).us) <= 50, "raw timing " + i);
            }
            check(Arrays.equals(r.data, p.data), "edited data or reordered messages " + i);
            if ((r.data[0] & 240) >= 160) check(p.us == r.us, "moved controller");
            if (i > 0) check(p.us >= polished.get(i - 1).us, "ordering");
        }
    }

    private static void clock() throws Exception {
        int[] jitter = {0, 1000, -3000, 21000, 0, -1000, 4000, -9000, 2000, -5000, 0};
        List<Event> a = new ArrayList<>();
        long phase = 91357;
        for (int i = 0; i < jitter.length; i++) {
            long t = phase + 500000L * i + jitter[i];
            a.add(e(t, 0x90, 60, 47 + i));
            a.add(e(t + 11500, 0x90, 61, 76));
            a.add(e(t + 142000, 0x80, 60, 3));
            a.add(e(t + 176000, 0x90, 61, 0));
        }
        Result r = MidiFiles.render(a, 6000000, 35, 0);
        compare(a, r);
        check(Math.abs(r.bpm - 120) < 1.2 && r.notes == 22, "pulse " + r.bpm);
        List<Event> p = read(r.polished);
        long late = p.get(12).us - phase - 1500000;
        check(late > 6000 && late < 20000, "light correction " + late);
        check(Math.abs(p.get(13).us - p.get(12).us - 11500) < 100, "chord spread");
        check(Math.abs(p.get(14).us - p.get(12).us - 142000) < 100, "duration");
        Result off = MidiFiles.render(a, 6000000, 0, 83);
        check(off.bpm == 83 && Arrays.equals(off.original, off.polished), "strength 0");
        for (int bpm : new int[]{64, 92, 120, 147, 170}) {
            a.clear();
            for (int i = 0; i < 30; ++i) {
                long t = phase + Math.round(60000000.0 * i / bpm) + jitter[i % jitter.length];
                a.add(e(t, 0x90, 60, 50));
                a.add(e(t + 100000, 0x80, 60, 10));
            }
            r = MidiFiles.render(a, 0, 35, 0);
            check(Math.abs(r.bpm - bpm) < 1.5, "tempo " + bpm + " found " + r.bpm);
        }
    }

    private static void pedals() throws Exception {
        List<Event> a = Arrays.asList(
            e(0, 0xc1, 7), e(10000, 0xd1, 88), e(15000, 0xe1, 0, 64),
            e(18000, 0x91, 59, 99), e(60000, 0xb1, 64, 35),
            e(330000, 0xb1, 64, 111), e(500000, 0x91, 59, 103),
            e(510000, 0x91, 59, 0), e(750000, 0xb1, 66, 127),
            e(995000, 0x90, 59, 110), e(1010000, 0xb0, 123, 0),
            e(1512000, 0x92, 48, 30), e(1512000, 0xb2, 64, 127), e(1562000, 0xb2, 121, 0)
        );
        Result r = MidiFiles.render(a, 2000000, 100, 120);
        compare(a, r);
        List<Event> p = read(r.polished);
        check(r.notes == 4 && p.size() == a.size() + 4, "disconnect count " + p.size());
        int[][] expected = {{0x81,59,0},{0xb1,64,0},{0xb1,66,0},{0x82,48,0}};
        for (int i = 0; i < 4; i++) {
            Event tail = p.get(i + a.size());
            check(Arrays.equals(tail.data, e(0, expected[i]).data) && tail.us == 2000000, "disconnect tail");
        }
    }

    private static void oddCases() throws Exception {
        check(read(MidiFiles.render(Collections.emptyList(), 0, 35, 0).polished).isEmpty(), "empty");
        List<Event> a = Arrays.asList(e(0, 0xf8), e(0, 0x90, 65), e(0, 0x90, 42, 255),
                                      e(1000, 0x80, 63, 0), e(0, 0x90, 63, 100));
        Result r = MidiFiles.render(a, 0, 0, 0);
        check(r.notes == 1 && read(r.original).size() == 2, "validation");
        a = Arrays.asList(e(0, 0x90, 62, 89), e(30000000000L, 0x80, 62, 0));
        compare(a, MidiFiles.render(a, 30000000000L, 90, 220));
        a = new ArrayList<>();
        for (int i = 0; i < 16; ++i) {
            long t = 100000L + 500000L * i;
            a.add(e(t, 0x90, 60, 77));
            a.add(e(t + 42000, 0x90, 61, 80));
            a.add(e(t + 105000, 0x90, 62, 75));
            a.add(e(t + 155000, 0xb0, 123, 0));
        }
        r = MidiFiles.render(a, 9000000, 100, 120);
        check(Arrays.equals(r.original, r.polished), "fast arpeggio");
        a.clear();
        for (int i = 0; i < 24; ++i) {
            long t = 147000L + 500000L * i;
            a.add(e(t, 0x90, 60, 112));
            a.add(e(t + 120000, 0x80, 60, 0));
            a.add(e(t + 309000, 0x90, 60, 68));
            a.add(e(t + 394000, 0x80, 60, 0));
        }
        r = MidiFiles.render(a, 13000000, 100, 120);
        check(Arrays.equals(r.original, r.polished), "swing");
    }

    private static void randomized() throws Exception {
        Random random = new Random(413393);
        for (int n = 0; n < 100; n++) {
            ArrayList<Event> a = new ArrayList<>();
            long t = 0;
            for (int i = 0; i < 250; i++) {
                t += random.nextInt(3) == 0 ? random.nextInt(4) : random.nextInt(240000);
                int c = random.nextInt(3), k = 60 + random.nextInt(3), v = random.nextInt(128);
                switch (random.nextInt(7)) {
                    case 0: a.add(e(t, 0xb0 + c, 64, v)); break;
                    case 1: a.add(e(t, 0xa0 + c, k, v)); break;
                    case 2: case 3: a.add(e(t, 0x80 + c, k, v)); break;
                    default: a.add(e(t, 0x90 + c, k, v));
                }
            }
            compare(a, MidiFiles.render(a, t, 100, 40 + random.nextInt(181)));
        }
    }

    public static void main(String[] args) throws Exception {
        clock();
        pedals();
        oddCases();
        randomized();
        System.out.println("RenderTest OK: raw time, tempo, chord, groove, arpeggio, pedal, disconnect, long rests and 25,000 random events");
    }
}
