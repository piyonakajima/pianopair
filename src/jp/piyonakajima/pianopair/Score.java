package jp.piyonakajima.pianopair;

import java.io.ByteArrayOutputStream;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.List;

/**
 * A 4/4 piano sketch on a sixteenth-note grid. Key releases determine printed
 * durations. Pedal, expression and the original timing stay in the MIDI files.
 */
public final class Score {
    private Score() {}

    private static final int BAR = 16;
    private static final String[] TYPES = {"16th", "eighth", "quarter", "half", "whole"};
    private static final String STEPS = "CCDEEFFGAABB";
    private static final int[] ALTER = {0, 1, 0, -1, 0, 0, 1, 0, -1, 0, -1, 0};

    private static final class Note {
        final int key, start;
        int end;
        Note(int key, int start) { this.key = key; this.start = start; }
        void close(int at) { end = Math.max(start + 1, at); }
    }

    private static List<Note> quantize(List<MidiFiles.Event> events, double bpm) {
        List<MidiFiles.Event> sorted = new ArrayList<>();
        for (MidiFiles.Event e : events)
            if (e != null && e.data.length == 3 && e.data[1] >= 0 && e.data[2] >= 0)
                sorted.add(e);
        Collections.sort(sorted, (a, b) -> Long.compare(a.us, b.us));
        Note[][] open = new Note[16][128];
        List<Note> notes = new ArrayList<>();
        int tick = 0;
        for (MidiFiles.Event event : sorted) {
            byte[] data = event.data;
            int op = data[0] & 0xf0, key = data[1];
            Note[] channel = open[data[0] & 15];
            long time = Math.round(event.us * bpm / 15000000.0);
            if (time > Integer.MAX_VALUE - BAR) throw new IllegalArgumentException("Take too long");
            tick = (int) time;
            if (op == 0xb0 && (key == 120 || key >= 123)) {
                for (Note n : channel) if (n != null) n.close(tick);
                Arrays.fill(channel, null);
            } else if ((op == 0x80 || op == 0x90) && key >= 12) {
                // The lowest octave representable in MusicXML starts at C0.
                if (channel[key] != null) channel[key].close(tick);
                channel[key] = null;
                if (op == 0x90 && data[2] != 0) {
                    channel[key] = new Note(key, tick);
                    notes.add(channel[key]);
                }
            }
        }
        // A disconnected keyboard may never send the final key releases.
        for (Note[] channel : open)
            for (Note n : channel) if (n != null) n.close(Math.max(tick, n.start + 4));

        // Fold layered MIDI channels onto a single keyboard. Keep re-attacks
        // distinct, but print just one head for simultaneous unisons.
        List<Note> merged = new ArrayList<>();
        Note[] last = new Note[128];
        for (Note n : notes) {
            Note prev = last[n.key];
            if (prev != null && prev.start == n.start) {
                prev.end = Math.max(prev.end, n.end);
            } else {
                if (prev != null && prev.end > n.start) {
                    n.end = Math.max(n.end, prev.end);
                    prev.end = n.start;
                }
                merged.add(n);
                last[n.key] = n;
            }
        }
        return merged;
    }

    public static byte[] musicXml(List<MidiFiles.Event> events, double bpm) {
        if (!(bpm > 0) || Double.isInfinite(bpm)) bpm = 120;
        bpm = Math.round(bpm * 100) / 100.0;
        List<Note> notes = quantize(events, bpm);
        int end = 1;
        for (Note n : notes) end = Math.max(end, n.end);
        ByteArrayOutputStream out = new ByteArrayOutputStream();
        StringBuilder xml = new StringBuilder();
        xml.append("<?xml version=\"1.0\" encoding=\"UTF-8\"?>\n")
           .append("<score-partwise version=\"4.0\"><part-list><score-part id=\"P1\">")
           .append("<part-name>Piano</part-name></score-part></part-list><part id=\"P1\">\n");
        Note[][] grid = new Note[BAR][128];
        Note[] active = new Note[128];
        int next = 0;
        for (int bar = 0; bar < end; bar += BAR) {
            xml.append("<measure number=\"").append(bar / BAR + 1).append("\">\n");
            if (bar == 0) {
                xml.append("<attributes><divisions>4</divisions><time><beats>4</beats>")
                   .append("<beat-type>4</beat-type></time><staves>2</staves>")
                   .append("<clef number=\"1\"><sign>G</sign><line>2</line></clef>")
                   .append("<clef number=\"2\"><sign>F</sign><line>4</line></clef></attributes>\n")
                   .append("<direction placement=\"above\"><direction-type><metronome>")
                   .append("<beat-unit>quarter</beat-unit><per-minute>").append(bpm)
                   .append("</per-minute></metronome></direction-type><sound tempo=\"")
                   .append(bpm).append("\"/></direction>\n");
            }
            String previous = null;
            for (int t = 0; t < BAR; t++) {
                while (next < notes.size() && notes.get(next).start == bar + t) {
                    Note n = notes.get(next++);
                    active[n.key] = n;
                }
                for (int k = 0; k < 128; k++) {
                    if (active[k] != null && active[k].end <= bar + t) active[k] = null;
                    grid[t][k] = active[k];
                }
                String h = harmony(active, bar + t);
                if (h != null && !h.equals(previous)) {
                    xml.append("<harmony>").append(h).append("<offset>").append(t)
                       .append("</offset><staff>1</staff></harmony>\n");
                    previous = h;
                }
            }
            staff(xml, grid, bar, 1, 60, 128);
            xml.append("<backup><duration>16</duration></backup>\n");
            staff(xml, grid, bar, 2, 12, 60);
            xml.append("</measure>\n");
            if (bar + BAR >= end) xml.append("</part></score-partwise>\n");
            byte[] bytes = xml.toString().getBytes(StandardCharsets.UTF_8);
            out.write(bytes, 0, bytes.length);
            xml.setLength(0);
        }
        return out.toByteArray();
    }

    private static boolean same(Note[] a, Note[] b, int from, int to) {
        for (int k = from; k < to; k++) if (a[k] != b[k]) return false;
        return true;
    }

    private static void staff(StringBuilder xml, Note[][] grid, int bar, int staff,
                              int from, int to) {
        for (int t = 0; t < BAR; ) {
            int until = t + 1;
            while (until < BAR && same(grid[t], grid[until], from, to)) until++;
            // Offbeat values end at the beat. Split larger values with ties.
            if (t % 4 != 0) until = Math.min(until, t + 4 - t % 4);
            int base = Integer.highestOneBit(until - t);
            int dur = base + (until - t >= base + base / 2 ? base / 2 : 0);
            boolean group = false;
            for (int k = from; k < to; k++) {
                Note n = grid[t][k];
                if (n == null) continue;
                note(xml, n, bar + t, staff, dur, group);
                group = true;
            }
            if (!group) note(xml, null, bar + t, staff, dur, false);
            t += dur;
        }
    }

    private static void note(StringBuilder xml, Note n, int at, int staff, int dur, boolean chord) {
        xml.append("<note>");
        if (chord) xml.append("<chord/>");
        if (n == null) xml.append(dur == BAR ? "<rest measure=\"yes\"/>" : "<rest/>");
        else xml.append("<pitch>").append(spell(n.key % 12, "")).append("<octave>")
                .append(n.key / 12 - 1).append("</octave></pitch>");
        xml.append("<duration>").append(dur).append("</duration>");
        boolean stop = n != null && n.start < at;
        boolean start = n != null && n.end > at + dur;
        if (stop) xml.append("<tie type=\"stop\"/>");
        if (start) xml.append("<tie type=\"start\"/>");
        int base = Integer.highestOneBit(dur);
        xml.append("<voice>").append(staff).append("</voice><type>")
           .append(TYPES[Integer.numberOfTrailingZeros(base)]).append("</type>");
        if (base != dur) xml.append("<dot/>");
        xml.append("<staff>").append(staff).append("</staff>");
        if (stop || start) {
            xml.append("<notations>");
            if (stop) xml.append("<tied type=\"stop\"/>");
            if (start) xml.append("<tied type=\"start\"/>");
            xml.append("</notations>");
        }
        xml.append("</note>\n");
    }

    private static String spell(int pc, String prefix) {
        String step = "<" + prefix + "step>" + STEPS.charAt(pc) + "</" + prefix + "step>";
        if (ALTER[pc] == 0) return step;
        return step + "<" + prefix + "alter>" + ALTER[pc] + "</" + prefix + "alter>";
    }

    private static final String[] KINDS = new String[4096];
    private static void kind(String name, int... intervals) {
        int mask = 1;
        for (int i : intervals) mask |= 1 << i;
        KINDS[mask] = name;
    }
    static {
        kind("major", 4, 7);
        kind("minor", 3, 7);
        kind("diminished", 3, 6);
        kind("augmented", 4, 8);
        kind("suspended-second", 2, 7);
        kind("suspended-fourth", 5, 7);
        kind("major-seventh", 4, 7, 11);
        kind("minor-seventh", 3, 7, 10);
        kind("dominant", 4, 7, 10);
        kind("half-diminished", 3, 6, 10);
        kind("diminished-seventh", 3, 6, 9);
        kind("major-sixth", 4, 7, 9);
        kind("minor-sixth", 3, 7, 9);
    }

    // Label only exact simultaneous pitch-class matches, preferring the bass
    // as root in ambiguous cases. A release alone cannot create a new label.
    private static String harmony(Note[] active, int tick) {
        int bass = -1, mask = 0;
        boolean attack = false;
        for (Note n : active) if (n != null) {
            if (bass == -1) bass = n.key % 12;
            mask |= 1 << (n.key % 12);
            if (n.start == tick) attack = true;
        }
        if (!attack || Integer.bitCount(mask) < 3) return null;
        for (int i = 0; i < 12; i++) {
            int root = (bass + i) % 12;
            int rotated = ((mask | mask << 12) >>> root) & 4095;
            String kind = KINDS[rotated];
            if (kind == null) continue;
            String h = "<root>" + spell(root, "root-") + "</root><kind>" + kind + "</kind>";
            if (root != bass) h += "<bass>" + spell(bass, "bass-") + "</bass>";
            return h;
        }
        return null;
    }
}
