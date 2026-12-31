package jp.piyonakajima.pianopair;

import java.util.ArrayList;

/**
 * Short offline piano audition of a format-0 file produced by MidiFiles.
 * No samples, external sound bank, music or Android dependencies. Only note
 * messages in the input create voices. This isn't the keyboard's own sound.
 */
public final class Preview {
    private static final int RATE = 22050, LIMIT = 30 * RATE, POLYPHONY = 24;
    private static final int BITS = 11, TABLE = 1 << BITS;
    private static final float[][] BODY = new float[9][TABLE], HAMMER = new float[9][TABLE];

    static {
        // Integrate partials once. Each row excludes harmonics above a given
        // cutoff. The hammer layer is brighter and decays faster than the body.
        double[] body = {0, .85, .38, .15, .055, .025, .009, .005, .002};
        double[] hammer = {0, 0, .18, .25, .21, .13, .10, .08, .055};
        for (int h = 1; h < BODY.length; h++) {
            for (int i = 0; i < TABLE; i++) {
                double partial = Math.sin(i * (2 * Math.PI / TABLE) * h);
                BODY[h][i] = BODY[h - 1][i] + (float) (body[h] * partial);
                HAMMER[h][i] = HAMMER[h - 1][i] + (float) (hammer[h] * partial);
            }
        }
    }

    private Preview() {}

    /** Returns PCM16 mono, 22,050 Hz. Renders up to 30 seconds from time zero. */
    public static byte[] wav(byte[] midi) {
        Cursor in = new Cursor(midi);
        if (in.u32() != 0x4d546864 || in.u32() != 6 || in.u16() != 0 || in.u16() != 1)
            throw new IllegalArgumentException("Expected a single-track MIDI file");
        int ppq = in.u16();
        if (ppq == 0 || ppq > 32767 || in.u32() != 0x4d54726b)
            throw new IllegalArgumentException("Expected a PPQ track");
        int len = in.u32();
        if (len < 0 || len > midi.length - in.pos) throw new IllegalArgumentException("Track length");
        in.limit = in.pos + len;
        Player player = new Player();
        int tempo = 500000, running = 0;
        double frame = 0;
        while (in.pos < in.limit && player.pos < LIMIT) {
            int ticks = in.vlq();
            frame += (double) ticks * RATE * tempo / (1000000.0 * ppq);
            player.renderUntil((int) Math.min(LIMIT, Math.round(frame)));
            if (player.pos == LIMIT) break;
            int status = in.u8();
            if (status < 128) {
                if (running == 0) throw new IllegalArgumentException("Missing running status");
                in.pos--;
                status = running;
            }
            if (status == 255) {
                int type = in.u8(), size = in.vlq();
                if (type == 47) break;
                if (type == 81 && size == 3) {
                    tempo = (in.u8() << 16) | in.u16();
                    if (tempo == 0) throw new IllegalArgumentException("Zero tempo");
                } else in.skip(size);
            } else if (status == 240 || status == 247) {
                in.skip(in.vlq());
                running = 0;
            } else if (status < 240) {
                running = status;
                int op = status & 240;
                int key = in.u8(), value = op == 192 || op == 208 ? 0 : in.u8();
                if (key > 127 || value > 127) throw new IllegalArgumentException("Invalid MIDI data");
                player.message(op, status & 15, key, value);
            } else throw new IllegalArgumentException("Invalid status");
        }
        for (Voice v : player.voices) v.damp();
        player.renderUntil(Math.min(LIMIT, player.pos + RATE * 3 / 4));
        return player.write();
    }

    private static final class Cursor {
        final byte[] b;
        int limit, pos;
        Cursor(byte[] data) {
            if (data == null) throw new IllegalArgumentException("MIDI required");
            b = data;
            limit = data.length;
        }
        int u8() {
            if (pos >= limit) throw new IllegalArgumentException("Truncated MIDI");
            return b[pos++] & 255;
        }
        int u16() { return (u8() << 8) | u8(); }
        int u32() { return (u16() << 16) | u16(); }
        void skip(int n) {
            if (n < 0 || n > limit - pos) throw new IllegalArgumentException("Invalid event length");
            pos += n;
        }
        int vlq() {
            int value = 0;
            for (int i = 0; i < 4; i++) {
                int b = u8();
                value = (value << 7) | (b & 127);
                if (b < 128) return value;
            }
            throw new IllegalArgumentException("Overlong delta or length");
        }
    }

    private static final class Voice {
        final int channel, key, step1, step2, step3;
        final float[] body, hammer;
        int phase1, phase2, phase3;
        boolean pressed = true, captured, damped;
        float amp, brightness, decay, brightDecay, attack, attackStep;
        Voice(int channel, int key, int velocity, boolean soft) {
            this.channel = channel;
            this.key = key;
            // Use two slightly detuned strings and a short, bright attack.
            double hz = Math.min(RATE * .47, 440 * Math.pow(2, (key - 69) / 12.0));
            double step = hz * (4294967296.0 / RATE);
            step1 = (int) Math.round(step);
            step2 = (int) Math.round(step * 1.00165);
            step3 = (int) Math.round(step * 1.0006);
            int h = Math.max(1, Math.min(8, (int) (RATE * .48 / hz)));
            body = BODY[h];
            hammer = HAMMER[h];
            float force = (velocity / 127f) * (soft ? .72f : 1f);
            amp = force * (.38f + .62f * force);
            brightness = force;
            double seconds = Math.max(.34, 2.3 * Math.pow(.981, key - 32));
            decay = (float) Math.exp(-1.0 / (RATE * seconds));
            brightDecay = (float) Math.exp(-1.0 / (RATE * (.09 + .06 * seconds)));
            attackStep = 1f / (RATE * (.006f - .003f * force));
        }
        void damp() {
            if (damped) return;
            damped = true;
            decay = (float) Math.exp(-1.0 / (RATE * Math.max(.025, .095 - .0008 * key)));
        }
        void render(float[] out, int from, int to) {
            int p = phase1, q = phase2, r = phase3;
            float gain = amp, color = brightness, rise = attack;
            for (int i = from; i < to && gain > .00002f; ++i) {
                float sample = .68f * body[p >>> (32 - BITS)] +
                               .32f * body[q >>> (32 - BITS)] +
                               color * hammer[r >>> (32 - BITS)];
                out[i] += gain * rise * sample;
                p += step1;
                q += step2;
                r += step3;
                gain *= decay;
                color *= brightDecay;
                if (rise < 1) rise = Math.min(1, rise + attackStep);
            }
            phase1 = p; phase2 = q; phase3 = r;
            amp = gain; brightness = color; attack = rise;
        }
    }

    private static final class Player {
        final ArrayList<Voice> voices = new ArrayList<>(POLYPHONY);
        final float[] out = new float[LIMIT];
        final boolean[] sustain = new boolean[16], sostenuto = new boolean[16], soft = new boolean[16];
        int pos;

        void message(int op, int ch, int key, int value) {
            if (op == 144 && value != 0) {
                if (voices.size() == POLYPHONY) {
                    int quiet = 0;
                    for (int i = 1; i < voices.size(); ++i)
                        if (voices.get(i).amp < voices.get(quiet).amp) quiet = i;
                    Voice stolen = voices.remove(quiet);
                    // Fade the voice out in place over the next few milliseconds.
                    stolen.decay = .955f;
                    stolen.render(out, pos, Math.min(LIMIT, pos + 240));
                }
                voices.add(new Voice(ch, key, value, soft[ch]));
            } else if (op == 128 || op == 144) {
                for (Voice v : voices) if (v.channel == ch && v.pressed && v.key == key) {
                    v.pressed = false;
                    if (!sustain[ch] && !v.captured) v.damp();
                    break;
                }
            } else if (op == 176) {
                boolean down = value >= 64;
                if (key == 64) sustain[ch] = down;
                if (key == 67) soft[ch] = down;
                if (key == 66 && sostenuto[ch] != down) {
                    sostenuto[ch] = down;
                    for (Voice v : voices) if (v.channel == ch) v.captured = down && v.pressed;
                }
                if (key == 121) sustain[ch] = sostenuto[ch] = soft[ch] = false;
                for (Voice v : voices) if (v.channel == ch) {
                    if (key == 121) v.captured = false;
                    if (key >= 123) v.pressed = false;
                    if (key == 120) v.amp = 0;
                    if (!v.pressed && !sustain[ch] && !v.captured) v.damp();
                }
            }
        }

        void renderUntil(int end) {
            if (end <= pos) return;
            for (int i = voices.size() - 1; i >= 0; i--) {
                Voice v = voices.get(i);
                v.render(out, pos, end);
                if (v.amp <= .00002f) voices.remove(i);
            }
            pos = end;
        }

        byte[] write() {
            byte[] wav = new byte[44 + pos * 2];
            put(wav, 0, 0x46464952); // RIFF
            put(wav, 4, wav.length - 8);
            put(wav, 8, 0x45564157); // WAVE
            put(wav, 12, 0x20746d66); // fmt
            put(wav, 16, 16);
            put(wav, 20, 0x00010001); // PCM, mono
            put(wav, 24, RATE);
            put(wav, 28, RATE * 2);
            put(wav, 32, 0x00100002); // block align 2, 16 bits
            put(wav, 36, 0x61746164); // data
            put(wav, 40, pos * 2);
            float peak = 2f;
            for (int i = 0; i < pos; i++) {
                // Low-level early reflections, then fade even when cut at 30 s.
                float x = out[i];
                if (i >= 727) x += .122f * out[i - 727];
                if (i >= 1051) x += .076f * out[i - 1051];
                x *= Math.min(1f, (pos - i - 1) / (RATE * .08f));
                out[i] = x;
                peak = Math.max(peak, Math.abs(x));
            }
            float gain = 30900f / peak;
            for (int i = 0; i < pos; i++) {
                int pcm = Math.round(out[i] * gain);
                wav[44 + i * 2] = (byte) pcm;
                wav[45 + i * 2] = (byte) (pcm >> 8);
            }
            return wav;
        }
    }

    private static void put(byte[] dest, int offset, int x) {
        for (int i = 0; i < 4; i++) dest[offset + i] = (byte) (x >>> (8 * i));
    }
}
