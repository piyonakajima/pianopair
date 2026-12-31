package android.media.midi;

public abstract class MidiReceiver {
    public abstract void onSend(byte[] bytes, int offset, int count, long timestamp);
}
