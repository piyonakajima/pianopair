package jp.piyonakajima.pianopair;

import android.annotation.SuppressLint;
import android.bluetooth.BluetoothAdapter;
import android.bluetooth.BluetoothDevice;
import android.bluetooth.BluetoothManager;
import android.bluetooth.BluetoothProfile;
import android.bluetooth.le.BluetoothLeScanner;
import android.bluetooth.le.ScanCallback;
import android.bluetooth.le.ScanFilter;
import android.bluetooth.le.ScanResult;
import android.bluetooth.le.ScanSettings;
import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.Intent;
import android.content.IntentFilter;
import android.media.midi.MidiDevice;
import android.media.midi.MidiDeviceInfo;
import android.media.midi.MidiManager;
import android.media.midi.MidiOutputPort;
import android.media.midi.MidiReceiver;
import android.os.Build;
import android.os.Handler;
import android.os.Looper;
import android.os.ParcelUuid;
import android.os.SystemClock;

import java.io.Closeable;
import java.io.IOException;
import java.util.Arrays;
import java.util.List;
import java.util.Locale;

/** Receives one user-selected BLE instrument. All mutable state belongs to h. */
@SuppressLint("MissingPermission") // The service requests Nearby Devices before start.
public final class PianoLink {
    public interface Listener {
        void onStatus(String state, String detail);
        void onMidi(byte[] bytes, long timestampNs);
    }

    private static final ParcelUuid MIDI_SERVICE =
            ParcelUuid.fromString("03B80E5A-EDE8-4B33-A751-6CE34EC4C700");
    private static final long OPEN_TIMEOUT_MS = 18_000;
    private static final long SCAN_WINDOW_MS = 90_000;
    private static final long WATCH_MS = 8_000;
    private final Context context;
    private final Handler h;
    private final Listener listener;

    private BluetoothManager bluetooth;
    private BluetoothAdapter adapter;
    private MidiManager midi;
    private String address;
    private boolean watchingAdapter, watchingMidi;
    private BluetoothLeScanner scanner;
    private ScanCallback scan;
    private MidiDevice device;
    private MidiOutputPort port;
    private MidiReceiver receiver;
    private int generation;
    private long nextScanAt;
    private int failures;
    private Runnable timer;
    private boolean ready, savingBattery;
    private long lastPacketMs;

    public PianoLink(Context c, Handler h, Listener listener) {
        this.context = c.getApplicationContext();
        this.h = h;
        this.listener = listener;
    }

    public void start(String address) {
        dispatch(() -> begin(address));
    }

    public void stop() {
        dispatch(this::shutdown);
    }

    private void dispatch(Runnable runnable) {
        if (Looper.myLooper() == h.getLooper()) runnable.run();
        else h.post(runnable);
    }

    @SuppressWarnings("deprecation")
    private void begin(String requested) {
        String mac = requested == null ? "" : requested.trim().toUpperCase(Locale.ROOT);
        if (mac.equals(address) && ready) return;
        shutdown();
        if (!BluetoothAdapter.checkBluetoothAddress(mac)) {
            listener.onStatus("error", "接続する機器を選び直してください");
            return;
        }
        address = mac;
        savingBattery = false;
        failures = 0;
        try {
            bluetooth = context.getSystemService(BluetoothManager.class);
            adapter = bluetooth == null ? null : bluetooth.getAdapter();
            midi = context.getSystemService(MidiManager.class);
            if (adapter == null || midi == null) {
                fail("この端末ではBluetooth MIDIを使えません");
                return;
            }
            // The Bluetooth system app runs under a different UID. Recheck the
            // adapter itself instead of trusting any broadcast extras.
            IntentFilter filter = new IntentFilter(BluetoothAdapter.ACTION_STATE_CHANGED);
            if (Build.VERSION.SDK_INT >= 33) {
                context.registerReceiver(power, filter, null, h, Context.RECEIVER_EXPORTED);
            } else {
                context.registerReceiver(power, filter, null, h);
            }
            watchingAdapter = true;
            if (Build.VERSION.SDK_INT >= 33) {
                midi.registerDeviceCallback(MidiManager.TRANSPORT_MIDI_BYTE_STREAM, h::post, changes);
            } else {
                midi.registerDeviceCallback(changes, h);
            }
            watchingMidi = true;
        } catch (SecurityException e) {
            noPermission();
            return;
        } catch (RuntimeException e) {
            fail("MIDIを開始できません。もう一度お試しください");
            return;
        }
        find();
    }

    private final BroadcastReceiver power = new BroadcastReceiver() {
        @Override public void onReceive(Context c, Intent i) {
            if (address == null || !BluetoothAdapter.ACTION_STATE_CHANGED.equals(i.getAction())) return;
            if (!enabled() || ready) return;
            resetLink();
            failures = 0;
            find();
        }
    };

    private final MidiManager.DeviceCallback changes = new MidiManager.DeviceCallback() {
        @Override public void onDeviceRemoved(MidiDeviceInfo info) {
            if (device != null && device.getInfo().getId() == info.getId()) {
                retry("接続が切れました。再接続します");
            }
        }
    };

    private boolean enabled() {
        try {
            if (adapter.isEnabled()) return true;
        } catch (SecurityException e) {
            noPermission();
            return false;
        } catch (RuntimeException ignored) {
            // Bluetooth may still be restarting. The state broadcast wakes us early.
        }
        resetLink();
        later(this::find, 30_000);
        listener.onStatus("offline", "Bluetoothをオンにしてください");
        return false;
    }

    private void find() {
        if (address == null || !enabled()) return;
        try {
            BluetoothDevice selected = adapter.getRemoteDevice(address);
            // A device already connected by another app may no longer advertise.
            if (linked(selected)) {
                open(selected);
                return;
            }
            long wait = nextScanAt - SystemClock.elapsedRealtime();
            if (wait > 0) {
                later(this::find, wait);
                listener.onStatus("search", "再接続を待っています");
                return;
            }
            scanner = adapter.getBluetoothLeScanner();
            if (scanner == null) {
                retry("Bluetoothの準備を待っています");
                return;
            }
            // No unfiltered scan, even when the display is on. The UUID filter
            // covers controllers that cannot offload a random-address filter.
            List<ScanFilter> filters = Arrays.asList(
                    new ScanFilter.Builder().setDeviceAddress(address).build(),
                    new ScanFilter.Builder().setServiceUuid(MIDI_SERVICE).build());
            ScanSettings settings = new ScanSettings.Builder()
                    .setScanMode(savingBattery ? ScanSettings.SCAN_MODE_LOW_POWER : ScanSettings.SCAN_MODE_BALANCED).build();
            scan = new ScanCallback() {
                @Override public void onScanResult(int type, ScanResult result) {
                    h.post(() -> {
                        if (scan != this || result == null || result.getDevice() == null) return;
                        BluetoothDevice found = result.getDevice();
                        try {
                            if (address.equalsIgnoreCase(found.getAddress())) open(found);
                        } catch (SecurityException e) {
                            noPermission();
                        }
                    });
                }

                @Override public void onBatchScanResults(List<ScanResult> results) {
                    for (ScanResult result : results) onScanResult(0, result);
                }

                @Override public void onScanFailed(int code) {
                    h.post(() -> {
                        if (scan != this) return;
                        nextScanAt = SystemClock.elapsedRealtime() + 31_000;
                        retry("検索を一時停止しました。自動で再開します");
                    });
                }
            };
            // Leave room for the device picker's scan under Android's rate limit.
            nextScanAt = SystemClock.elapsedRealtime() + 8_000;
            scanner.startScan(filters, settings, scan);
            later(() -> {
                stopScan();
                // Do not leave a screen-off gap between scans.
                savingBattery = true;
                find();
            }, SCAN_WINDOW_MS);
            listener.onStatus("search", "ピアノの電源を入れてください");
        } catch (SecurityException e) {
            noPermission();
        } catch (RuntimeException e) {
            retry("機器を検索し直します");
        }
    }

    private boolean linked(BluetoothDevice target) {
        return bluetooth.getConnectionState(target, BluetoothProfile.GATT)
                == BluetoothProfile.STATE_CONNECTED;
    }

    private void open(BluetoothDevice target) {
        stopScan();
        final int token = ++generation;
        later(() -> retry("接続に時間がかかっています。再試行します"), OPEN_TIMEOUT_MS);
        try {
            // The system has no cancel-open API. Release a late result even if
            // the service's worker looper has already shut down.
            midi.openBluetoothDevice(target, opened -> {
                if (!h.post(() -> attach(token, target, opened))) close(opened);
            }, null);
            listener.onStatus("connecting", "ピアノに接続しています");
        } catch (SecurityException e) {
            noPermission();
        } catch (RuntimeException e) {
            retry("MIDI接続をやり直します");
        }
    }

    private void attach(int token, BluetoothDevice target, MidiDevice opened) {
        if (token != generation || address == null) {
            close(opened);
            return;
        }
        device = opened; // Keep a strong reference for the lifetime of BLE MIDI.
        try {
            if (device == null || device.getInfo().getOutputPortCount() == 0
                    || (port = device.openOutputPort(0)) == null) {
                retry("MIDIの受信ポートを開けません。再試行します");
                return;
            }
            receiver = new MidiReceiver() {
                @Override public void onSend(byte[] msg, int offset, int count, long timestamp) {
                    // The platform reuses msg after this method returns.
                    if (count <= 0) return;
                    long time = timestamp == 0 ? System.nanoTime() : timestamp;
                    byte[] bytes = Arrays.copyOfRange(msg, offset, offset + count);
                    h.post(() -> {
                        if (token != generation) return;
                        lastPacketMs = SystemClock.elapsedRealtime();
                        connected(target);
                        if (token == generation) listener.onMidi(bytes, time);
                    });
                }
            };
            port.connect(receiver);
            // Android may open a virtual MIDI port before GATT connects.
            checkGatt(target, SystemClock.elapsedRealtime() + OPEN_TIMEOUT_MS);
        } catch (SecurityException e) {
            noPermission();
        } catch (RuntimeException e) {
            retry("MIDIの受信をやり直します");
        }
    }

    private void checkGatt(BluetoothDevice target, long deadline) {
        if (ready) return;
        try {
            if (linked(target)) {
                connected(target);
            } else if (SystemClock.elapsedRealtime() >= deadline) {
                retry("ピアノとの接続をやり直します");
            } else {
                later(() -> checkGatt(target, deadline), 500);
            }
        } catch (SecurityException e) {
            noPermission();
        } catch (RuntimeException e) {
            retry("Bluetoothの接続を確認しています");
        }
    }

    private void connected(BluetoothDevice target) {
        if (ready) return;
        ready = true;
        savingBattery = false;
        failures = 0;
        later(() -> watch(target, 0), WATCH_MS);
        listener.onStatus("ready", "鍵盤を弾いてください");
    }

    // A few Bluetooth stacks miss device-removed callbacks. Handler timers use
    // uptime, so this check cannot wake a sleeping phone. Silence is normal.
    private void watch(BluetoothDevice target, int misses) {
        if (!ready) return;
        boolean recentlyActive = lastPacketMs != 0
                && SystemClock.elapsedRealtime() - lastPacketMs <= WATCH_MS + 1_000;
        int nextMisses;
        try {
            nextMisses = recentlyActive || linked(target) ? 0 : misses + 1;
        } catch (SecurityException e) {
            noPermission();
            return;
        } catch (RuntimeException unavailable) {
            // A failed query is not evidence of a disconnected instrument.
            nextMisses = 0;
        }
        if (nextMisses >= 3) {
            retry("接続が切れました。再接続します");
        } else {
            final int count = nextMisses;
            later(() -> watch(target, count), WATCH_MS);
        }
    }

    private void retry(String detail) {
        if (address == null) return;
        resetLink();
        failures = Math.min(5, failures + 1);
        later(this::find, 1000L << failures);
        listener.onStatus("offline", detail);
    }

    private void later(Runnable r, long delay) {
        cancelTimer();
        timer = r;
        h.postDelayed(r, delay);
    }

    private void cancelTimer() {
        if (timer != null) h.removeCallbacks(timer);
        timer = null;
    }

    private void noPermission() {
        fail("「付近のデバイス」の許可が必要です");
    }

    private void fail(String message) {
        shutdown();
        listener.onStatus("error", message);
    }

    private void stopScan() {
        ScanCallback current = scan;
        scan = null;
        if (scanner != null && current != null) {
            try { scanner.stopScan(current); } catch (RuntimeException ignored) {}
        }
        scanner = null;
    }

    private void resetLink() {
        ++generation;
        ready = false;
        lastPacketMs = 0;
        cancelTimer();
        stopScan();
        if (port != null && receiver != null) {
            try { port.disconnect(receiver); } catch (RuntimeException ignored) {}
        }
        close(port);
        close(device);
        port = null;
        receiver = null;
        device = null;
    }

    private void shutdown() {
        address = null;
        resetLink();
        if (watchingMidi) {
            try { midi.unregisterDeviceCallback(changes); } catch (RuntimeException ignored) {}
            watchingMidi = false;
        }
        if (watchingAdapter) {
            try { context.unregisterReceiver(power); } catch (RuntimeException ignored) {}
            watchingAdapter = false;
        }
    }

    private static void close(Closeable c) {
        if (c == null) return;
        try { c.close(); } catch (IOException | RuntimeException ignored) {}
    }
}
