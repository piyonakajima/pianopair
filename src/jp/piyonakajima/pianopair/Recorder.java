package jp.piyonakajima.pianopair;
import android.Manifest;
import android.app.*;
import android.content.*;
import android.content.pm.*;
import android.os.*;
import java.io.*;
import java.util.concurrent.*;

public final class Recorder extends Service implements PianoLink.Listener {
    static final String STOP="stop", END="end", RESTART="restart", RECOVER="recover";
    static final String CHANNEL="keys";
    static final int NID=405;
    static final ExecutorService disk=Executors.newSingleThreadExecutor();
    static SharedPreferences prefs(Context c){return c.getSharedPreferences("piano",MODE_PRIVATE);}
    static boolean granted(Context c){
        return c.checkSelfPermission(Manifest.permission.BLUETOOTH_SCAN)==PackageManager.PERMISSION_GRANTED
            &&c.checkSelfPermission(Manifest.permission.BLUETOOTH_CONNECT)==PackageManager.PERMISSION_GRANTED;
    }
    static final class Status{
        final String state,detail;
        final int notes;
        final long since;
        final boolean[] keys;
        final boolean pedal;
        Status(String s,String d,Capture cap){
            state=s;detail=d;
            notes=cap==null?0:cap.count();
            since=cap==null?0:cap.started();
            keys=cap==null?new boolean[128]:cap.keys();
            pedal=cap!=null&&cap.pedalDown();
        }
    }
    static volatile Status current=new Status("off","",null);
    private static volatile Recorder owner;
    static boolean alive(){return owner!=null;}
    private HandlerThread thread;
    private Handler h;
    private PianoLink link;
    private Capture cap;
    private MidiStream stream;
    private SharedPreferences options;
    private String address="";
    private String state="search",detail="ピアノを探しています";
    private String shown="";
    private int queued;
    private boolean closing;
    private PowerManager.WakeLock lock;
    @Override public IBinder onBind(Intent i){return null;}
    @Override public void onCreate(){
        super.onCreate();owner=this;
        options=prefs(this);
        NotificationChannel nc=new NotificationChannel(CHANNEL,"ピアノの待受",NotificationManager.IMPORTANCE_LOW);
        nc.setShowBadge(false);
        getSystemService(NotificationManager.class).createNotificationChannel(nc);
        thread=new HandlerThread("PianoInput");thread.start();h=new Handler(thread.getLooper());
        cap=new Capture(getFilesDir());stream=new MidiStream(this::message);
        lock=getSystemService(PowerManager.class).newWakeLock(PowerManager.PARTIAL_WAKE_LOCK,"PianoPair:performance");
        lock.setReferenceCounted(false);
        link=new PianoLink(this,h,this);
    }
    static void recover(Context c){
        Context app=c.getApplicationContext();
        File[] dormant=app.getFilesDir().listFiles((dir,name)->name.endsWith(".take"));
        if(dormant!=null&&dormant.length>0)disk.execute(()->new Archive(app).recover(dormant));
    }
    @Override public int onStartCommand(Intent intent,int flags,int id){
        String act=intent==null?"":intent.getAction();
        if(!granted(this)){
            options.edit().putString("warning","「付近のデバイス」を許可して再開してください。").apply();
            stopSelf();return START_NOT_STICKY;
        }
        try{
            startForeground(NID,notification("ピアノを確認しています",false),ServiceInfo.FOREGROUND_SERVICE_TYPE_CONNECTED_DEVICE);
        }catch(RuntimeException e){
            options.edit().putString("warning","待受を開始できません。アプリを開き直してください。").apply();
            stopSelf();return START_NOT_STICKY;
        }
        if(STOP.equals(act))options.edit().putBoolean("armed",false).commit();
        final boolean armed=options.getBoolean("armed",false);
        final String mac=options.getString("mac","");
        h.post(()->{
            shown="";
            if(!armed||mac.isEmpty()){
                if(mac.isEmpty())options.edit().putBoolean("armed",false).apply();
                closing=true;
                link.stop();end();cap.reset();stream.reset();address="";
                state="off";detail="待受を停止しました";show();
                stopIfIdle();return;
            }
            closing=false;
            if(END.equals(act))end();
            if(RECOVER.equals(act)&&!cap.running()&&queued==0&&!address.isEmpty())recover(this);
            if(!mac.equals(address)||RESTART.equals(act)||state.equals("error")){
                if(address.isEmpty())recover(this);
                link.stop();end();cap.reset();stream.reset();address=mac;
                link.start(address);
            }
            show();
        });
        return armed?START_STICKY:START_NOT_STICKY;
    }
    private Notification notification(String message,boolean playing){
        int flags=PendingIntent.FLAG_IMMUTABLE|PendingIntent.FLAG_UPDATE_CURRENT;
        PendingIntent open=PendingIntent.getActivity(this,0,new Intent(this,MainActivity.class),flags);
        PendingIntent stop=PendingIntent.getService(this,1,new Intent(this,Recorder.class).setAction(STOP),flags);
        Notification.Builder b=new Notification.Builder(this,CHANNEL)
            .setSmallIcon(R.drawable.small).setContentIntent(open)
            .setColor(0xff006b61).setContentTitle("PianoPair  ·  "+options.getString("name","MD-BT01"))
            .setContentText(message).setOngoing(true).setOnlyAlertOnce(true).setShowWhen(false)
            .setForegroundServiceBehavior(Notification.FOREGROUND_SERVICE_IMMEDIATE);
        if(playing){
            PendingIntent finish=PendingIntent.getService(this,2,new Intent(this,Recorder.class).setAction(END),flags);
            b.addAction(new Notification.Action.Builder(null,"ここで保存",finish).build());
        }
        b.addAction(new Notification.Action.Builder(null,"待受を停止",stop).build());
        return b.build();
    }
    private void show(){
        if(owner!=this)return;
        boolean playing=cap.running();
        String warning=options.getString("warning","");
        String line=playing?"録音中  ·  "+options.getInt("gap",12)+"秒の休止で保存":
            queued>0?"演奏を保存しています":!warning.isEmpty()?warning:
            state.equals("ready")?"接続済み  ·  弾くと自動録音":detail;
        current=new Status(playing?"recording":state,line,cap);
        if(!line.equals(shown)){
            shown=line;
            try{getSystemService(NotificationManager.class).notify(NID,notification(line,playing));}catch(RuntimeException ignored){}
        }
    }
    @Override public void onStatus(String s,String text){
        state=s;detail=text;
        if(!s.equals("ready")){
            end();stream.reset();cap.reset();
        }
        if(s.equals("error"))options.edit().putString("warning",text).apply();
        show();
    }
    @Override public void onMidi(byte[] bytes,long ns){
        if(!closing&&state.equals("ready"))stream.feed(bytes,ns);
    }
    private void message(byte[] b,long ns){
        long now=SystemClock.elapsedRealtime();
        if(cap.due(now,options.getInt("gap",12)))end();
        boolean before=cap.running();
        cap.receive(b,ns,now,System.currentTimeMillis());
        if(!cap.running())return;
        if(!before){
            hold();h.postDelayed(timer,500);
        }
        if(cap.journalFailed)options.edit().putString("warning","一時保存に失敗しました。空き容量を確認してください。").apply();
        show();
    }
    private final Runnable timer=new Runnable(){
        @Override public void run(){
            if(!cap.running())return;
            if(!lock.isHeld())hold();
            if(cap.due(SystemClock.elapsedRealtime(),options.getInt("gap",12)))end();
            else h.postDelayed(this,500);
        }
    };
    private void hold(){
        try{lock.acquire(3*60*60*1000L);}catch(RuntimeException ignored){}
    }
    private void stopIfIdle(){
        if(!cap.running()&&queued==0){
            if(lock.isHeld())lock.release();
            if(closing&&!options.getBoolean("armed",false))stopSelf();
        }
    }
    private void end(){
        if(!cap.running())return;
        h.removeCallbacks(timer);
        Capture.Take t=cap.finish(System.nanoTime());
        queued++; show();
        disk.execute(()->{
            Archive ar=new Archive(getApplicationContext());
            try{ar.save(t,false);}
            catch(Exception e){
                ar.warn(t.path.exists()?"未保存の演奏があります。空き容量を確認して再試行してください。":"保存に失敗しました。端末の空き容量を確認してください。");
            }finally{h.post(()->{queued--;show();stopIfIdle();});}
        });
    }
    @Override public void onDestroy(){
        if(owner==this){owner=null;current=new Status("off","",null);}
        h.post(()->{
            closing=true;link.stop();end();
            if(lock.isHeld())lock.release();
            thread.quitSafely();
        });
        stopForeground(STOP_FOREGROUND_REMOVE);
        super.onDestroy();
    }
}
