package jp.piyonakajima.pianopair;

import java.io.ByteArrayInputStream;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import javax.sound.sampled.AudioFormat;
import javax.sound.sampled.AudioInputStream;
import javax.sound.sampled.AudioSystem;
import jp.piyonakajima.pianopair.MidiFiles.Event;

/** No music fixtures. Synthetic single-note pulses exercise PCM export. */
public final class PreviewTest {
    static void check(boolean b, String m) { if (!b) throw new AssertionError(m); }
    static Event event(long us, int type, int key, int v) {
        return new Event(us, new byte[]{(byte) type, (byte) key, (byte) v});
    }
    static byte[] pulse(int velocity, int sustain) {
        return Preview.wav(MidiFiles.render(Arrays.asList(
            event(200000, 0x90, 69, velocity), event(250000, 0xb0, 64, sustain),
            event(400000, 0x80, 69, 10), event(1400000, 0xb0, 64, 0)
        ), 1500000, 35, 112).polished);
    }
    static int sample(byte[] data, int i) {
        return (short) ((data[44 + i * 2] & 255) | (data[45 + i * 2] << 8));
    }
    static double rms(byte[] data, int startMs, int endMs) {
        double sum = 0;
        int start = 22050 * startMs / 1000, end = 22050 * endMs / 1000;
        for (int i = start; i < end; i++) {
            double v = sample(data, i);
            sum += v * v;
        }
        return Math.sqrt(sum / (end - start));
    }
    public static void main(String... args) throws Exception {
        byte[] soft = pulse(32, 0), loud = pulse(120, 0), held = pulse(120, 127);
        AudioInputStream in = AudioSystem.getAudioInputStream(new ByteArrayInputStream(loud));
        AudioFormat f = in.getFormat();
        check(f.getSampleRate() == 22050 && f.getSampleSizeInBits() == 16 && !f.isBigEndian()
              && f.getChannels() == 1 && f.getEncoding().equals(AudioFormat.Encoding.PCM_SIGNED), "wave header");
        check(Math.abs(in.getFrameLength() - 22050 * 2.25) < 3, "time and tail");
        check(rms(loud, 0, 198) == 0, "silence before attack");
        check(rms(loud, 220, 350) > rms(soft, 220, 350) * 3, "velocity");
        check(rms(held, 850, 1150) > 1000 && rms(loud, 850, 1150) < 15, "sustain pedal");
        check(rms(held, 2100, 2200) < 4, "released");
        double best = -1;
        int hz = 0;
        for (int h = 400; h < 481; h++) {
            double re = 0, im = 0;
            for (int i = 5000; i < 23000; i++) {
                double a = i * 2 * Math.PI * h / 22050;
                re += Math.cos(a) * sample(held, i);
                im += Math.sin(a) * sample(held, i);
            }
            double power = re * re + im * im;
            if (power > best) { best = power; hz = h; }
        }
        check(Math.abs(hz - 440) <= 1, "frequency " + hz);
        byte[] empty = Preview.wav(MidiFiles.render(Collections.emptyList(), 0, 35, 0).original);
        check(rms(empty, 0, 650) == 0, "no generated notes");
        ArrayList<Event> dense = new ArrayList<>();
        dense.add(event(0, 0xb0, 64, 127));
        for (int i = 0; i < 2000; ++i) dense.add(event(i * 22000L, 0x90, 69, 110));
        MidiFiles.Result input = MidiFiles.render(dense, 50000000, 0, 123);
        long t0 = System.nanoTime();
        byte[] longWave = Preview.wav(input.original);
        long millis = (System.nanoTime() - t0) / 1000000;
        check(longWave.length == 44 + 2 * 22050 * 30, "30s cap");
        check(sample(longWave, 22050 * 30 - 1) == 0, "fade");
        for (int i = 0; i < 22050 * 30; i++) check(Math.abs(sample(longWave,i)) <= 30901, "headroom");
        boolean rejected = false;
        try { Preview.wav(Arrays.copyOf(input.original, 30)); }
        catch (IllegalArgumentException expected) { rejected = true; }
        check(rejected, "truncated track");
        System.out.println("PreviewTest OK: 22050 Hz mono PCM16, velocity, sustain, " + hz
            + " Hz tone, no extra notes, 30 s cap, polyphony, invalid input (" + millis + " ms desktop JVM)");
    }
}
