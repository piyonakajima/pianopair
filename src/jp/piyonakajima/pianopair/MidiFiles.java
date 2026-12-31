package jp.piyonakajima.pianopair;

import java.io.ByteArrayOutputStream;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.List;

/**
 * Writes a single-channel-message stream as two standard format 0 MIDI files.
 * Input time is relative to the start of the take, in microseconds.
 * The raw file preserves the input, up to rounding to one MIDI tick. Playback
 * always has a defined end, including when the player turns off the keyboard.
 */
public final class MidiFiles {
    private MidiFiles() {}

    public static final class Event {
        public final long us;
        public final byte[] data;
        public Event(long us, byte[] data) {
            this.us = Math.max(0, us);
            this.data = data.clone();
        }
        private boolean attack() { return (data[0] & 240) == 144 && data[2] != 0; }
        private boolean release() {
            return (data[0] & 240) == 128 || ((data[0] & 240) == 144 && data[2] == 0);
        }
    }

    public static final class Result {
        public final byte[] original, polished;
        public final double bpm;
        public final int notes;
        private Result(byte[] original, byte[] polished, double bpm, int notes) {
            this.original = original;
            this.polished = polished;
            this.bpm = bpm;
            this.notes = notes;
        }
    }

    private static final int PPQ = 15360;
    private static final long CHORD_US = 30000;
    private static final int[] PEDALS = {64, 66, 67, 69};

    /** All attacks in a cluster move by the same amount, including rolled chords. */
    private static final class Cluster {
        final int first;
        final long us;
        int last;
        Cluster(int index, long us) { this.first = this.last = index; this.us = us; }
    }

    private static boolean valid(byte[] b) {
        if (b.length < 2 || b[0] >= 0 || (b[0] & 240) == 240) return false;
        int type = b[0] & 240;
        if (b.length != ((type == 192 || type == 208) ? 2 : 3)) return false;
        for (int i = 1; i < b.length; ++i) if (b[i] < 0) return false;
        return true;
    }

    /**
     * strength is 0..100. bpmHint is 0 for detection, or 40..220 for manual tempo.
     * Uncertain phrases are left alone. No pitch, velocity or controller editing.
     */
    public static Result render(List<Event> events, long endUs, int strength, int bpmHint) {
        ArrayList<Event> take = new ArrayList<>(events.size());
        for (Event event : events) if (event != null && valid(event.data)) take.add(event);
        // A stable sort retains the incoming order of simultaneous MIDI messages.
        Collections.sort(take, (a, b) -> Long.compare(a.us, b.us));
        long end = Math.max(0, endUs);
        if (!take.isEmpty()) end = Math.max(end, take.get(take.size() - 1).us);

        ArrayList<Cluster> groups = new ArrayList<>();
        int notes = 0;
        Cluster last = null;
        for (int i = 0; i < take.size(); ++i) {
            Event e = take.get(i);
            if (!e.attack()) continue;
            notes++;
            if (last == null || e.us - last.us > CHORD_US) {
                last = new Cluster(i, e.us);
                groups.add(last);
            } else {
                last.last = i;
            }
        }
        double bpm = bpmHint >= 40 && bpmHint <= 220 ? bpmHint : estimate(groups);
        int tempo = (int) Math.round(60000000.0 / bpm);
        long[] shift = new long[take.size()];
        byte[] raw = encode(take, end, tempo, shift);
        if (strength <= 0 || groups.size() < 4) return new Result(raw, raw.clone(), bpm, notes);
        adjust(take, groups, end, tempo, Math.min(100, strength) / 100.0, shift);
        return new Result(raw, encode(take, end, tempo, shift), bpm, notes);
    }

    /*
     * Estimate pulse from short differences, not absolute timestamps: a long
     * rest or a slightly drifting beat should not change the phase of the
     * entire piece. A bounded, uniform sample keeps long takes inexpensive.
     */
    private static double estimate(List<Cluster> groups) {
        int n = groups.size();
        if (n < 4) return 120;
        int samples = Math.min(n - 1, 256), count = 0;
        double[] gaps = new double[samples * 8];
        for (int s = 0; s < samples; s++) {
            int i = (int) ((long) s * (n - 1) / samples);
            for (int j = i + 1; j < n && j <= i + 8; j++) {
                long gap = groups.get(j).us - groups.get(i).us;
                if (gap > 3200000) break;
                if (gap >= 70000) gaps[count++] = gap;
            }
        }
        if (count < 3) return 120;
        double best = -1, winner = 120;
        for (int pass = 0; pass < 2; pass++) {
            int center = (int) Math.round(winner * 100);
            int lo = pass == 0 ? 4000 : Math.max(4000, center - 50);
            int hi = pass == 0 ? 22000 : Math.min(22000, center + 50);
            for (int hz100 = lo; hz100 <= hi; hz100 += pass == 0 ? 50 : 2) {
                double bpm = hz100 / 100.0, beat = 60000000.0 / bpm;
                double score = 0;
                for (int i = 0; i < count; i++) {
                    double d = gaps[i];
                    // Prefer a quarter-note pulse, but allow eighths, sixteenths and triplets.
                    int k = (int) (4 * d / beat + 0.5);
                    double weight = k == 4 ? 1.08 : k % 4 == 0 ? .91 : k % 2 == 0 ? .8 : .54;
                    double width = Math.min(26000, beat * .06) + .004 * d;
                    double error = (d - k * beat * .25) / width;
                    double v = k == 0 ? 0 : weight / (1 + error * error);
                    int t = (int) (3 * d / beat + 0.5);
                    if (t % 3 != 0) {
                        error = (d - t * beat / 3) / width;
                        v = Math.max(v, .61 / (1 + error * error));
                    }
                    score += v;
                }
                // Small tie-breaker for half/double-time ambiguity.
                score = score / count - .09 * Math.abs(Math.log(bpm / 112.0));
                if (score > best) { best = score; winner = bpm; }
            }
        }
        return best < .29 ? 120 : winner;
    }

    /*
     * Estimate local phase relative to the target attack. Prefer other beats
     * at the same metrical position, so a repeated swing or laid-back offbeat
     * stays intact. Fall back to straight or triplet subdivisions only when
     * enough neighbours agree. A median rejects isolated early/late notes.
     */
    private static double correction(List<Cluster> g, int index, double beat, double[] offsets) {
        long origin = g.get(index).us;
        for (int div : new int[]{1, 2, 4, 3}) {
            double cell = beat / div;
            double window = Math.min(56000, .39 * cell);
            int count = 0;
            for (int j = Math.max(0, index - 14); j <= Math.min(g.size() - 1, index + 14); ++j) {
                if (index == j) continue;
                long diff = g.get(j).us - origin;
                if (Math.abs(diff) > 4.15 * beat) continue;
                long step = Math.round(diff / cell);
                if (step == 0) continue;
                double delta = diff - step * cell;
                if (Math.abs(delta) <= window) offsets[count++] = delta;
            }
            if (count < 3) continue;
            Arrays.sort(offsets, 0, count);
            double median = (offsets[(count - 1) / 2] + offsets[count / 2]) * .5;
            int votes = 0;
            for (int j = 0; j < count; j++)
                if (Math.abs(offsets[j] - median) <= Math.min(22000, cell * .2)) votes++;
            if (votes < 3 || votes * 3 < count * 2) continue;
            return Math.max(-36000, Math.min(36000, median));
        }
        return 0;
    }

    private static void adjust(List<Event> a, List<Cluster> g, long end, double beat,
                               double strength, long[] shift) {
        double[] offsets = new double[28];
        for (int i = 0; i < g.size(); i++) {
            Cluster c = g.get(i);
            long right = a.get(c.last).us;
            // Leave grace notes and runs too fast for the local grid untouched.
            double ornament = Math.min(85000, .19 * beat);
            if ((i > 0 && c.us - a.get(g.get(i - 1).last).us < ornament) ||
                (i + 1 < g.size() && g.get(i + 1).us - right < ornament)) continue;

            // Controllers (including half-pedal), pressure and bend are immovable.
            // Neither an attack nor an entire chord may cross such an event.
            int before = c.first - 1, after = c.last + 1;
            while (before >= 0 && a.get(before).release()) before--;
            while (after < a.size() && a.get(after).release()) after++;
            long leftGap = c.us - (before < 0 ? 0 : a.get(before).us);
            long rightGap = (after == a.size() ? end : a.get(after).us) - right;
            long cap = Math.min(leftGap, rightGap) / 5;
            for (int k = c.first; k <= c.last; k++) {
                Event e = a.get(k);
                if (!e.attack() && !e.release()) cap = 0;
            }
            if (cap == 0) continue;
            long movement = Math.round(strength * correction(g, i, beat, offsets));
            movement = Math.max(-cap, Math.min(cap, movement));
            Arrays.fill(shift, c.first, c.last + 1, movement);
        }

        // Try to move a release with its own attack. When that would reorder
        // events, bound the shift against both adjacent timeline anchors.
        @SuppressWarnings("unchecked")
        ArrayDeque<Long>[] open = (ArrayDeque<Long>[]) new ArrayDeque<?>[2048];
        int next = 0;
        for (int i = 0; i < a.size(); i++) {
            Event e = a.get(i);
            int chan = e.data[0] & 15, key = chan * 128 + e.data[1];
            if (e.attack()) {
                if (open[key] == null) open[key] = new ArrayDeque<>();
                open[key].addLast(shift[i]);
            } else if (e.release()) {
                long desired = open[key] == null || open[key].isEmpty() ? 0 : open[key].removeFirst();
                if (next <= i) {
                    next = i + 1;
                    while (next < a.size() && a.get(next).release()) next++;
                }
                long prevTime = i == 0 ? 0 : a.get(i - 1).us;
                long prevShift = i == 0 ? 0 : shift[i - 1];
                long nextTime = next == a.size() ? end : a.get(next).us;
                long nextShift = next == a.size() ? 0 : shift[next];
                long l = (e.us - prevTime + 1) / 2, r = (nextTime - e.us + 1) / 2;
                long lo = Math.max(prevShift - l, nextShift - r);
                long hi = Math.min(prevShift + l, nextShift + r);
                shift[i] = Math.max(lo, Math.min(hi, desired));
            } else if (clearsKeys(e)) {
                Arrays.fill(open, chan * 128, (chan + 1) * 128, null);
            }
        }
    }

    private static boolean clearsKeys(Event e) {
        return (e.data[0] & 240) == 176 && (e.data[1] == 120 || e.data[1] >= 123);
    }

    private static byte[] encode(List<Event> a, long end, int tempo, long[] shift) {
        ByteArrayOutputStream track = new ByteArrayOutputStream();
        track.write(0); track.write(255); track.write(81); track.write(3);
        track.write(tempo >>> 16); track.write(tempo >>> 8); track.write(tempo);

        int[][] held = new int[16][128];
        boolean[][] pedals = new boolean[16][128];
        long tick = 0, lastAttack = -1;
        for (int i = 0; i < a.size(); ++i) {
            Event e = a.get(i);
            long at = Math.round((e.us + shift[i]) * (double) PPQ / tempo);
            delta(track, at - tick);
            tick = at;
            track.write(e.data, 0, e.data.length);
            int ch = e.data[0] & 15, key = e.data[1];
            if (e.attack()) {
                held[ch][key]++;
                lastAttack = tick;
            } else if (e.release()) {
                if (held[ch][key] > 0) held[ch][key]--;
            } else if ((e.data[0] & 240) == 176) {
                if (clearsKeys(e)) Arrays.fill(held[ch], 0);
                if (key == 121) Arrays.fill(pedals[ch], false);
                else pedals[ch][key] = e.data[2] != 0;
            }
        }
        long stop = Math.max(lastAttack + 1, Math.round(end * (double) PPQ / tempo));
        delta(track, stop - tick);
        for (int ch = 0; ch < 16; ++ch) {
            for (int key = 0; key < 128; ++key) {
                for (int j = 0; j < held[ch][key]; ++j) {
                    track.write(128 | ch); track.write(key); track.write(0); track.write(0);
                }
            }
            for (int pedal : PEDALS) if (pedals[ch][pedal]) {
                track.write(176 | ch); track.write(pedal); track.write(0); track.write(0);
            }
        }
        track.write(255); track.write(47); track.write(0);
        ByteArrayOutputStream file = new ByteArrayOutputStream(track.size() + 22);
        word(file, 0x4d546864); word(file, 6); word(file, 1); // format 0, one track
        file.write(PPQ >>> 8); file.write(PPQ);
        word(file, 0x4d54726b); word(file, track.size());
        byte[] body = track.toByteArray();
        file.write(body, 0, body.length);
        return file.toByteArray();
    }

    private static void word(ByteArrayOutputStream out, int v) {
        out.write(v >>> 24); out.write(v >>> 16); out.write(v >>> 8); out.write(v);
    }

    private static void delta(ByteArrayOutputStream out, long ticks) {
        if (ticks < 0) throw new IllegalStateException("Non-monotonic MIDI time");
        // A MIDI variable-length quantity may occupy at most four bytes.
        while (ticks > 0x0fffffff) {
            out.write(255); out.write(255); out.write(255); out.write(127);
            out.write(255); out.write(127); out.write(0);
            ticks -= 0x0fffffff;
        }
        if (ticks >= 1 << 21) out.write((int) (ticks >>> 21) | 128);
        if (ticks >= 1 << 14) out.write((int) (ticks >>> 14) | 128);
        if (ticks >= 1 << 7) out.write((int) (ticks >>> 7) | 128);
        out.write((int) ticks & 127);
    }
}
