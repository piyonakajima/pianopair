import android.bluetooth.le.BluetoothLeScanner;
import android.bluetooth.le.ScanCallback;
import android.bluetooth.le.ScanResult;
import android.content.Context;
import android.media.midi.MidiDevice;
import android.media.midi.MidiDeviceInfo;
import android.media.midi.MidiManager;
import android.media.midi.MidiReceiver;
import android.os.Build;
import android.os.Handler;
import android.os.Looper;
import java.util.Arrays;
import java.util.Locale;
import jp.piyonakajima.pianopair.PianoLink;

/**
 * Host-only state transitions with a virtual clock and simulated callbacks.
 * SDK numbers exercise branching, not actual OS versions, radio or hardware.
 */
public final class PianoLinkTest implements PianoLink.Listener {
    private static final String MAC = "AA:BB:CC:11:22:55";
    private static final String OTHER = "AA:33:44:88:66:00";
    private final Context context = new Context();
    private final Handler worker = new Handler();
    private final MidiManager midi = context.midi;
    private final BluetoothLeScanner scanner = context.bt.adapter.scanner;
    private final PianoLink link = new PianoLink(context, worker, this);
    private String status;
    private byte[] data;
    private long time;

    @Override public void onStatus(String state, String detail) {
        assert worker.getLooper() == Looper.myLooper() : "wrong status thread";
        assert !detail.isEmpty();
        status = state;
    }

    @Override public void onMidi(byte[] bytes, long timestampNs) {
        assert worker.getLooper() == Looper.myLooper() : "wrong MIDI thread";
        expect("ready");
        data = bytes;
        time = timestampNs;
    }

    private void expect(String expected) {
        assert expected.equals(status) : "actual=" + status + " expected=" + expected;
    }

    private void start() {
        link.start(MAC.toLowerCase(Locale.ROOT));
        worker.drain();
    }

    private void stop() {
        link.stop();
        worker.drain();
        assert worker.idle() && context.receiver == null;
        assert midi.callback == null && scanner.callback == null;
    }

    private void found() {
        scanner.found(MAC);
        worker.drain();
        expect("connecting");
        assert scanner.callback == null;
    }

    private MidiDevice open() {
        MidiDevice device = new MidiDevice();
        midi.pending.onDeviceOpened(device);
        worker.drain();
        return device;
    }

    private void selectionAndPermissions() {
        link.start("bad-address");
        worker.drain();
        expect("error");
        stop();
        context.bt.denied = true;
        start();
        expect("error");
        stop();
        context.bt.denied = false;
        start();
        expect("search");
        assert MAC.equals(scanner.address);
        scanner.found(OTHER);
        worker.drain();
        expect("search");
        assert midi.pending == null;

        ScanCallback old = scanner.callback;
        old.onBatchScanResults(Arrays.asList(new ScanResult(OTHER), new ScanResult(MAC)));
        old.onScanFailed(5);
        worker.drain();
        expect("connecting");
        assert scanner.callback == null;
        MidiDevice device = open();
        worker.advance(500);
        expect("connecting"); // MIDI port can open before the radio connects.
        context.bt.connected = true;
        worker.advance(500);
        expect("ready");
        stop();
        assert device.closed && device.port.closed;
    }

    private void dataAndWatchdog() {
        start();
        found();
        context.bt.connected = true;
        MidiDevice device = open();
        expect("ready");
        byte[] scratch = {0, 12, 13, 14, 0};
        MidiReceiver receiver = device.port.receiver;
        receiver.onSend(scratch, 1, 3, 12345);
        scratch[1] = 33;
        worker.drain();
        assert time == 12345 && Arrays.equals(data, new byte[] {12, 13, 14});

        context.bt.connected = false;
        worker.advance(18_000);
        expect("ready"); // Missing status reports alone are not enough.
        receiver.onSend(scratch, 1, 3, 0);
        worker.drain();
        assert time != 0;
        worker.advance(18_000);
        expect("ready"); // Fresh bytes supersede a stale radio state.
        worker.advance(12_000);
        expect("offline");
        assert device.closed && device.port.closed;
        data = null;
        receiver.onSend(scratch, 0, 2, 3);
        worker.drain();
        assert data == null : "bytes from a closed port";
        worker.advance(3_000);
        expect("search");
        stop();
    }

    private void removalAndPower() {
        context.bt.connected = true;
        start();
        expect("connecting"); // Another app already established GATT.
        assert scanner.starts == 0;
        MidiDevice device = open();
        expect("ready");
        midi.removed(new MidiDeviceInfo());
        worker.drain();
        expect("ready");
        context.bt.connected = false;
        midi.removed(device.info);
        worker.drain();
        expect("offline");
        assert device.closed && device.port.closed;
        worker.advance(8_000);
        expect("search");
        context.power(false);
        expect("offline");
        assert scanner.callback == null;
        worker.advance(31_000);
        expect("offline");
        context.power(true);
        expect("search");
        found();
        context.bt.connected = true;
        device = open();
        expect("ready");
        context.power(false);
        expect("offline");
        assert device.closed && device.port.closed;
        stop();
    }

    private void overnight() {
        start();
        int starts=scanner.starts;
        worker.advance(270_500);
        assert scanner.starts>starts;
        expect("search");
        found();
        context.bt.connected=true;
        open();
        expect("ready");
        stop();
    }

    private void timeoutsAndLateResults() {
        start();
        found();
        MidiManager.OnDeviceOpenedListener late = midi.pending;
        worker.advance(18_000);
        expect("offline");
        worker.advance(12_000);
        expect("search");
        found();
        MidiDevice stale = new MidiDevice();
        late.onDeviceOpened(stale);
        worker.drain();
        assert stale.closed;
        MidiDevice device = open();
        worker.advance(18_000); // GATT never connected.
        expect("offline");
        assert device.closed;
        worker.advance(35_000);
        expect("search");
        int starts = scanner.starts;
        scanner.callback.onScanFailed(6);
        worker.drain();
        worker.advance(30_000);
        assert scanner.starts == starts : "scan limit ignored";
        worker.advance(3_000);
        assert scanner.starts == starts + 1;
        found();
        late = midi.pending;
        stop();
        worker.closed = true;
        stale = new MidiDevice();
        late.onDeviceOpened(stale);
        assert stale.closed : "late device leaked after shutdown";
    }

    public static void main(String[] args) {
        if (!PianoLinkTest.class.desiredAssertionStatus()) throw new AssertionError("Use java -ea");
        for (int sdk = 31; sdk <= 36; sdk++) {
            Build.VERSION.SDK_INT = sdk;
            new PianoLinkTest().selectionAndPermissions();
            new PianoLinkTest().dataAndWatchdog();
            new PianoLinkTest().removalAndPower();
            new PianoLinkTest().overnight();
            new PianoLinkTest().timeoutsAndLateResults();
        }
        System.out.println("PianoLinkTest passed (host fakes, SDK_INT 31..36)");
    }
}
