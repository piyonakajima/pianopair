package jp.piyonakajima.pianopair;
import android.content.*;
public final class Boot extends BroadcastReceiver {
    @Override public void onReceive(Context c, Intent i) {
        if (Intent.ACTION_BOOT_COMPLETED.equals(i.getAction()) || Intent.ACTION_MY_PACKAGE_REPLACED.equals(i.getAction())) {
            if (Recorder.prefs(c).getBoolean("armed",false) && Recorder.granted(c)) {
                try { c.startForegroundService(new Intent(c,Recorder.class)); }
                catch (RuntimeException e) { Recorder.prefs(c).edit().putString("warning","待受を再開するにはアプリを開いてください。").apply(); }
            }
        }
    }
}
