package jp.piyonakajima.pianopair;

import java.util.ArrayDeque;
import java.util.Arrays;

public final class StreamTest {
    private final ArrayDeque<byte[]> messages = new ArrayDeque<>();
    private final ArrayDeque<Long> times = new ArrayDeque<>();
    private final MidiStream stream = new MidiStream((data, ns) -> {
        messages.add(data);
        times.add(ns);
    });

    private static byte[] bytes(int... values) {
        byte[] data = new byte[values.length];
        for (int i = 0; i < values.length; i++) data[i] = (byte) values[i];
        return data;
    }

    private void expect(long ns, int... values) {
        byte[] actual = messages.remove();
        long actualNs = times.remove();
        if (actualNs != ns || !Arrays.equals(actual, bytes(values))) {
            throw new AssertionError("Unexpected message " + Arrays.toString(actual)
                    + " at " + actualNs + " ns");
        }
    }

    private void empty() {
        if (!messages.isEmpty()) throw new AssertionError("Unexpected extra output");
    }

    private void channels() {
        for (int status = 0x80; status <= 0xef; status++) {
            stream.reset();
            stream.feed(bytes(1, 127, status), 0);
            stream.feed(bytes(), 10);
            empty();
            if ((status >> 4) == 12 || (status >> 4) == 13) {
                stream.feed(bytes(0, 127), 20);
                expect(0, status, 0);
                expect(20, status, 127);
            } else {
                stream.feed(bytes(0), 10);
                empty();
                stream.feed(bytes(127, 3), 20);
                stream.feed(bytes(5), 30);
                expect(0, status, 0, 127);
                expect(20, status, 3, 5);
            }
            empty();
        }
    }

    private void interruptions() {
        for (int rt = 0xf8; rt <= 0xff; rt++) {
            stream.feed(bytes(0xe0, rt, 12, rt, 34, rt, 56, rt, 78), rt);
            expect(rt, 0xe0, 12, 34);
            expect(rt, 0xe0, 56, 78);
            empty();
        }
        for (int sys = 0xf0; sys <= 0xf7; sys++) {
            stream.feed(bytes(0xb0, 1, sys, 2, 3, 4), 40);
            stream.feed(bytes(5, 0xf8, 6, 0xd1, 12), 50);
            expect(50, 0xd1, 12);
            empty();
        }
        stream.feed(bytes(0xf0, 0x7d, 0, 1, 2), 60);
        stream.feed(new byte[8192], 61);
        stream.feed(bytes(0xf8, 3, 0xf7, 4, 5), 62);
        empty();
        stream.feed(bytes(0x91, 1, 0x82, 2, 3, 0xc0, 4, 0x90, 5, 0), 70);
        expect(70, 0x82, 2, 3);
        expect(70, 0xc0, 4);
        expect(70, 0x90, 5, 0);
        stream.feed(bytes(6), 71);
        stream.reset();
        stream.feed(bytes(7, 8, 9), 72);
        empty();
    }

    public static void main(String[] args) {
        StreamTest test = new StreamTest();
        test.channels();
        test.interruptions();
        System.out.println("StreamTest passed");
    }
}
