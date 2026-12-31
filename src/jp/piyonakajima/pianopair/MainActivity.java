package jp.piyonakajima.pianopair;
import android.Manifest;
import android.annotation.SuppressLint;
import android.app.*;
import android.bluetooth.*;
import android.bluetooth.le.*;
import android.content.*;
import android.content.pm.PackageManager;
import android.graphics.*;
import android.graphics.drawable.*;
import android.media.*;
import android.net.Uri;
import android.os.*;
import android.provider.Settings;
import android.view.*;
import android.widget.*;
import org.json.*;
import java.text.SimpleDateFormat;
import java.util.*;
import java.io.*;

@SuppressLint("MissingPermission")
public final class MainActivity extends Activity {
    private static final int PAPER=0xfff3f5f2,INK=0xff142e2c,GRAY=0xff506b66,
        FOREST=0xff103c38, GREEN=0xff006c5f, MINT=0xffa9eed2,
        SOFT=0xffe2f2ea,WHITE=0xffffffff, CORAL=0xffffa280;
    private final Handler main=new Handler(Looper.getMainLooper());
    private SharedPreferences prefs;
    private TextView primary,settings,device,state,detail,indicators,level,notice,change,finish,subtitle,more;
    private LinearLayout list,left,warning;
    private Keyboard keyboard;
    private int displayLimit=8;
    private String listData="",pending="";
    private boolean wide;
    private AlertDialog picker;
    private BluetoothLeScanner scanner;
    private ScanCallback callback;
    private MediaPlayer player;
    private TextView playing;
    private final Runnable tick=new Runnable(){
        public void run(){refresh();main.postDelayed(this,"recording".equals(Recorder.current.state)?85:600);}
    };
    private int dp(float n){return Math.round(n*getResources().getDisplayMetrics().density);}
    private LinearLayout box(boolean row){
        LinearLayout b=new LinearLayout(this);
        b.setOrientation(row?LinearLayout.HORIZONTAL:LinearLayout.VERTICAL);
        if(row)b.setGravity(Gravity.CENTER_VERTICAL);
        return b;
    }
    private void pad(View v,int x,int y){v.setPadding(dp(x),dp(y),dp(x),dp(y));}
    private GradientDrawable bg(int fill,int r){
        GradientDrawable g=new GradientDrawable();g.setColor(fill);g.setCornerRadius(dp(r));return g;
    }
    private void add(LinearLayout b,View v,int gap){
        LinearLayout.LayoutParams p=new LinearLayout.LayoutParams(-1,-2);
        p.topMargin=dp(gap);b.addView(v,p);
    }
    private void flex(LinearLayout b,View v,int left){
        LinearLayout.LayoutParams p=new LinearLayout.LayoutParams(0,-2,1);p.leftMargin=dp(left);b.addView(v,p);
    }
    private TextView label(String s,int size,int color,boolean bold){
        TextView t=new TextView(this);t.setText(s);t.setTextSize(size);t.setTextColor(color);
        t.setIncludeFontPadding(false);t.setLineSpacing(dp(2),1);
        if(bold)t.setTypeface(Typeface.create("sans-serif-medium",Typeface.NORMAL),Typeface.BOLD);
        return t;
    }
    private TextView button(String s,int fill,int color,View.OnClickListener listener){
        TextView t=label(s,14,color,true);
        t.setGravity(Gravity.CENTER);pad(t,12,11);t.setMinHeight(dp(46));t.setFocusable(true);
        t.setBackground(new RippleDrawable(android.content.res.ColorStateList.valueOf(0x28157965),bg(fill,15),bg(WHITE,15)));
        t.setOnClickListener(listener);
        t.setAccessibilityDelegate(new View.AccessibilityDelegate(){
            public void onInitializeAccessibilityNodeInfo(View host,android.view.accessibility.AccessibilityNodeInfo info){
                super.onInitializeAccessibilityNodeInfo(host,info);info.setClassName(Button.class.getName());
            }});
        return t;
    }
    private TextView body(String s){return label(s,13,GRAY,false);}
    private LinearLayout panel(){
        LinearLayout b=box(false);b.setBackground(bg(WHITE,20));pad(b,17,17);return b;
    }
    private ScrollView scroll(LinearLayout b){
        ScrollView s=new ScrollView(this);s.setVerticalScrollBarEnabled(false);
        s.addView(b,new ScrollView.LayoutParams(-1,-2));return s;
    }
    private void say(String s){Toast.makeText(this,s,Toast.LENGTH_LONG).show();}
    @Override public void onCreate(Bundle saved){
        super.onCreate(saved);prefs=Recorder.prefs(this);
        if(saved!=null)pending=saved.getString("pending","");
        getWindow().setDecorFitsSystemWindows(false);
        wide=getResources().getConfiguration().screenWidthDp>=690;
        LinearLayout root=box(false);root.setBackgroundColor(PAPER);
        root.setOnApplyWindowInsetsListener((v,in)->{
            Insets i=in.getInsets(WindowInsets.Type.systemBars()|WindowInsets.Type.displayCutout());
            v.setPadding(i.left,i.top,i.right,i.bottom);return in;
        });
        LinearLayout head=box(true);pad(head,20,10);
        ImageView icon=new ImageView(this);icon.setImageResource(R.drawable.appmark);
        icon.setBackground(bg(FOREST,11));icon.setClipToOutline(true);
        head.addView(icon,dp(36),dp(36));
        flex(head,label("PianoPair",23,INK,true),10);
        settings=button("設定",WHITE,GREEN,v->settings());head.addView(settings);
        add(root,head,0);
        LinearLayout body=box(wide);body.setGravity(Gravity.TOP);
        left=box(false);left.setPadding(dp(16),dp(5),dp(wide?8:16),dp(wide?30:4));
        LinearLayout hero=box(false);hero.setBackground(bg(FOREST,25));pad(hero,20,20);
        LinearLayout line=box(true);
        device=label("",13,MINT,true);device.setLetterSpacing(.045f);flex(line,device,0);
        indicators=label("",12,WHITE,true);line.addView(indicators);
        add(hero,line,0);
        state=label("",26,WHITE,true);add(hero,state,17);
        detail=label("",13,0xffc4dcd5,false);add(hero,detail,6);
        keyboard=new Keyboard(this);
        LinearLayout.LayoutParams p=new LinearLayout.LayoutParams(-1,dp(57));
        p.topMargin=dp(22);hero.addView(keyboard,p);
        finish=button("ここで保存して次の演奏へ",CORAL,INK,v->command(Recorder.END));
        add(hero,finish,14);
        add(left,hero,0);
        LinearLayout actions=box(true);
        primary=button("",GREEN,WHITE,v->toggle());primary.setTextSize(16);primary.setMinHeight(dp(54));
        flex(actions,primary,0);
        change=button("機器変更",WHITE,GREEN,v->request("pick"));change.setMinHeight(dp(54));
        LinearLayout.LayoutParams actionP=new LinearLayout.LayoutParams(-2,-2);actionP.leftMargin=dp(9);
        actions.addView(change,actionP);add(left,actions,13);
        warning=panel();warning.setBackground(bg(0xffffe8d9,18));
        notice=label("",14,0xff803d28,false);add(warning,notice,0);
        add(warning,button("再試行",WHITE,INK,v->retry()),11);add(left,warning,12);
        LinearLayout pair=panel();
        add(pair,label("1回の演奏を2つのMIDIに",15,INK,true),0);
        add(pair,body("原演奏は弾いたまま。補正版は強弱とペダルを保ち、打鍵のずれを少しだけ整えます。"),7);
        level=label("",13,GREEN,true);add(pair,level,12);
        pair.setOnClickListener(v->settings());add(left,pair,13);
        LinearLayout right=box(false);right.setPadding(dp(wide?8:16),dp(wide?6:20),dp(16),dp(32));
        add(right,label("最近の演奏",20,INK,true),0);
        subtitle=body("");add(right,subtitle,4);
        list=box(false);add(right,list,0);
        more=button("さらに表示",WHITE,GREEN,v->{displayLimit+=12;listData="";refresh();});
        add(right,more,10);
        if(wide){
            body.addView(scroll(left),new LinearLayout.LayoutParams(0,-1,1));
            body.addView(scroll(right),new LinearLayout.LayoutParams(0,-1,1));
            root.addView(body,new LinearLayout.LayoutParams(-1,0,1));
        }else{
            add(body,left,0);add(body,right,0);root.addView(scroll(body),new LinearLayout.LayoutParams(-1,0,1));
        }
        setContentView(root);
        if(!Recorder.alive()&&!prefs.getBoolean("armed",false))Recorder.recover(this);
        refresh();
    }
    @Override protected void onSaveInstanceState(Bundle out){
        out.putString("pending",pending);super.onSaveInstanceState(out);
    }
    @Override protected void onResume(){
        super.onResume();
        if(!Recorder.alive()&&prefs.getBoolean("armed",false)&&Recorder.granted(this))command("");
        main.removeCallbacks(tick);tick.run();
    }
    @Override protected void onPause(){main.removeCallbacks(tick);super.onPause();}
    @Override protected void onStop(){
        if(picker!=null)picker.dismiss();stopPlaying();super.onStop();
    }
    @Override protected void onDestroy(){
        stopScan();main.removeCallbacksAndMessages(null);super.onDestroy();
    }
    private static String clock(long s){
        s=Math.max(s,0);
        return String.format(Locale.US,"%02d:%02d",s/60,s%60);
    }
    private void refresh(){
        Recorder.Status now=Recorder.current;
        String mac=prefs.getString("mac","");
        boolean armed=prefs.getBoolean("armed",false),active=Recorder.alive()&&armed;
        boolean rec=now.state.equals("recording");
        String deviceName=prefs.getString("name","MD-BT01");
        String text=now.detail,title="電源待ち";
        device.setText(mac.isEmpty()?"BLUETOOTH MIDI":deviceName);
        indicators.setText(rec?(now.pedal?"●  PEDAL":"●  REC"):active?"●  AUTO":"○  OFF");
        indicators.setTextColor(rec?CORAL:MINT);
        if(mac.isEmpty()){title="ピアノを登録";text="電源を入れたら「ピアノを探す」を押して、MD-BT01を選んでください。";}
        else if(!active){title=armed?"待受を確認":"待受オフ";text=armed?"待受を再開してください。":"再開すると、次からはピアノの電源を入れるだけで接続します。";}
        else if(rec){
            title="録音中   "+clock((System.currentTimeMillis()-now.since)/1000);
            text=now.notes+" 音   ·   "+prefs.getInt("gap",12)+"秒の休止で保存";
        }
        else if(now.state.equals("ready")){title="録音待ち";text="最初の一音から自動で録音します";}
        else if(now.state.equals("connecting"))title="接続中";
        else if(now.state.equals("offline"))title="再接続待ち";
        else if(now.state.equals("error"))title="要確認";
        state.setText(title);detail.setText(text);keyboard.display(now.keys);
        primary.setText(mac.isEmpty()?"ピアノを探す":active?rec?"保存して待受を停止":"待受を停止":"待受を開始");
        change.setVisibility(!mac.isEmpty()&&!rec?View.VISIBLE:View.GONE);
        finish.setVisibility(rec?View.VISIBLE:View.GONE);
        int tempo=prefs.getInt("tempo",0);
        level.setText("補正 "+prefs.getInt("strength",35)+"%   ·   "+(tempo==0?"テンポ自動":tempo+" BPM")+"   ·   休止 "+prefs.getInt("gap",12)+"秒");
        String warn=prefs.getString("warning","");
        warning.setVisibility(warn.isEmpty()?View.GONE:View.VISIBLE);notice.setText(warn);
        String data=prefs.getString("takes","[]");
        if(!data.equals(listData)){
            listData=data;
            populate();
        }
    }
    private void toggle(){
        if(Recorder.alive()&&prefs.getBoolean("armed",false)){
            prefs.edit().putBoolean("armed",false).apply();
            command(Recorder.STOP);
        }else request(prefs.getString("mac","").isEmpty()?"pick":"arm");
    }
    private void retry(){
        prefs.edit().remove("warning").apply();
        if(!Recorder.granted(this)){request(prefs.contains("mac")?"arm":"pick");return;}
        if(!Recorder.alive()){Recorder.recover(this);if(prefs.getBoolean("armed",false))command("");}
        else if(Recorder.current.state.equals("error"))command(Recorder.RESTART);
        else command(Recorder.RECOVER);
    }
    private void command(String act){
        try{startForegroundService(new Intent(this,Recorder.class).setAction(act));}
        catch(RuntimeException e){say("待受を開始できませんでした。権限と電池設定を確認してください。");}
    }
    private void request(String intent){
        pending=intent;
        ArrayList<String> perms=new ArrayList<>();
        if(!Recorder.granted(this)){
            perms.add(Manifest.permission.BLUETOOTH_SCAN);perms.add(Manifest.permission.BLUETOOTH_CONNECT);
        }
        if(Build.VERSION.SDK_INT>=33&&checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS)!=PackageManager.PERMISSION_GRANTED&&!prefs.getBoolean("notifAsked",false)){
            perms.add(Manifest.permission.POST_NOTIFICATIONS);prefs.edit().putBoolean("notifAsked",true).apply();
        }
        if(!perms.isEmpty()){requestPermissions(perms.toArray(new String[0]),110);return;}
        proceed();
    }
    @Override public void onRequestPermissionsResult(int code,String[] perms,int[] grants){
        super.onRequestPermissionsResult(code,perms,grants);
        if(code==110)proceed();
    }
    private void appInfo(){
        startActivity(new Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS,Uri.parse("package:"+getPackageName())));
    }
    private void proceed(){
        if(!Recorder.granted(this)){
            new AlertDialog.Builder(this).setTitle("ピアノを検出するには")
                .setMessage("アプリ情報の「権限」で「付近のデバイス」を許可してください。")
                .setPositiveButton("アプリ情報",(d,i)->appInfo()).setNegativeButton("閉じる",null).show();return;
        }
        BluetoothManager manager=getSystemService(BluetoothManager.class);
        BluetoothAdapter adapter=manager==null?null:manager.getAdapter();
        if(adapter==null){say("Bluetoothが利用できません");return;}
        if(!adapter.isEnabled()){
            try{startActivityForResult(new Intent(BluetoothAdapter.ACTION_REQUEST_ENABLE),114);}
            catch(Exception e){say("Bluetoothをオンにしてください。");}
            return;
        }
        if("pick".equals(pending))pick(adapter);else arm();
        pending="";
    }
    @Override protected void onActivityResult(int req,int result,Intent data){
        super.onActivityResult(req,result,data);
        if(req==114&&result==RESULT_OK)proceed();
    }
    private void arm(){
        prefs.edit().putBoolean("armed",true).remove("warning").apply();command(Recorder.RESTART);
    }
    private void stopScan(){
        if(scanner!=null&&callback!=null)try{scanner.stopScan(callback);}catch(RuntimeException ignored){}
        scanner=null;callback=null;
    }
    private void pick(BluetoothAdapter adapter){
        if(picker!=null)picker.dismiss();
        LinearLayout inner=box(false);pad(inner,22,15);
        TextView note=body("機器を検索中…   ピアノの電源を入れてください。");
        add(inner,note,0);
        LinearLayout found=box(false);add(inner,found,5);
        add(inner,body("登録するのは1台だけです。見つからないときは、他の端末との接続を切り、ランプの点滅を確認してください。"),16);
        add(inner,body("登録すると待受を開始し、端末の再起動後も再開します。いつでも画面や通知から停止できます。"),10);
        picker=new AlertDialog.Builder(this).setTitle("MIDI機器を選択").setView(scroll(inner))
            .setPositiveButton("再検索",null).setNegativeButton("閉じる",null).create();
        picker.setOnDismissListener(d->{if(picker==d){stopScan();picker=null;}});
        picker.show();
        picker.getButton(AlertDialog.BUTTON_POSITIVE).setOnClickListener(v->pick(adapter));
        HashSet<String> seen=new HashSet<>();
        ParcelUuid midi=ParcelUuid.fromString("03b80e5a-ede8-4b33-a751-6ce34ec4c700");
        callback=new ScanCallback(){
            @Override public void onScanFailed(int code){
                if(callback!=this)return;
                note.setText("検索を開始できませんでした。30秒後に再検索してください。");stopScan();
            }
            @Override public void onScanResult(int type,ScanResult r){
                if(callback!=this||r==null||r.getDevice()==null)return;
                BluetoothDevice dev=r.getDevice();ScanRecord rec=r.getScanRecord();
                String addr=dev.getAddress(),adv=rec==null?null:rec.getDeviceName();
                if(adv==null)try{adv=dev.getName();}catch(RuntimeException ignored){}
                boolean service=rec!=null&&rec.getServiceUuids()!=null&&rec.getServiceUuids().contains(midi);
                boolean yamaha=adv!=null&&adv.toUpperCase(Locale.ROOT).replace("-","").contains("MDBT01");
                if((!service&&!yamaha)||!seen.add(addr))return;
                String name=adv==null?"Bluetooth MIDI":adv;
                note.setText("登録する機器をタップしてください。");
                add(found,button(name+"\n"+addr,SOFT,GREEN,v->{
                    if(picker!=null)picker.dismiss();
                    stopScan();
                    prefs.edit().putString("name",name).putString("mac",addr).apply();
                    arm();
                }),8);
            }
            @Override public void onBatchScanResults(List<ScanResult> results){for(ScanResult r:results)onScanResult(0,r);}
        };
        ScanCallback started=callback;
        try{
            scanner=adapter.getBluetoothLeScanner();
            scanner.startScan(Collections.emptyList(),new ScanSettings.Builder()
                .setScanMode(ScanSettings.SCAN_MODE_LOW_LATENCY).build(),callback);
            main.postDelayed(()->{
                if(callback!=started)return;
                if(seen.isEmpty())note.setText("見つかりませんでした。「再検索」を押してください。");
                stopScan();
            },21000);
        }catch(Exception e){stopScan();note.setText("Bluetoothと「付近のデバイス」の許可を確認してください。");}
    }
    private void populate(){
        list.removeAllViews();stopPlaying();
        JSONArray a=Archive.list(this);
        subtitle.setText("内部ストレージ / "+Archive.FOLDER);
        more.setVisibility(a.length()>displayLimit?View.VISIBLE:View.GONE);
        if(a.length()==0){
            LinearLayout empty=panel();
            add(empty,label("まだ録音はありません",15,INK,true),0);
            add(empty,body("接続後に数音弾き、鍵盤とペダルを離してみてください。保存された2つの演奏をここで聴き比べられます。"),8);
            add(list,empty,12);return;
        }
        for(int i=0;i<Math.min(a.length(),displayLimit);i++){
            JSONObject t=a.optJSONObject(i);if(t==null)continue;
            LinearLayout card=panel();
            String date=new SimpleDateFormat("M月d日  HH:mm:ss",Locale.JAPAN).format(new Date(t.optLong("time")));
            LinearLayout title=box(true);flex(title,label(date,16,INK,true),0);
            title.addView(label(clock(t.optLong("us")/1000000),14,GREEN,true));add(card,title,0);
            String bpm=String.format(Locale.US,"%.1f",t.optDouble("bpm",120));
            add(card,body((t.optBoolean("rescued")?"復旧済み  ·  ":"")+t.optInt("notes")+"音   ·   "+(t.optInt("tempo")==0?"推定 ":"")+bpm+" BPM   ·   補正 "+t.optInt("strength")+"%"),6);
            LinearLayout plays=box(true);
            flex(plays,button("▶  原演奏",PAPER,INK,v->play(t,"raw",(TextView)v)),0);
            flex(plays,button("▶  補正版",SOFT,GREEN,v->play(t,"edit",(TextView)v)),9);
            add(card,plays,13);
            LinearLayout opts=box(true);flex(opts,body("試聴は先頭30秒まで"),0);
            opts.addView(button("共有する",WHITE,GREEN,v->sharePicker(t)));
            add(card,opts,4);card.setPadding(dp(16),dp(16),dp(16),dp(4));
            add(list,card,12);
        }
    }
    private int playId;
    private void stopPlaying(){
        playId++;
        if(player!=null){player.release();player=null;}
        if(playing!=null){playing.setText((String)playing.getTag());playing=null;}
    }
    private void play(JSONObject take,String field,TextView btn){
        boolean halt=btn==playing;stopPlaying();if(halt)return;
        int id=playId;
        playing=btn;btn.setTag(btn.getText().toString());btn.setText("準備中…");
        Uri uri=Uri.parse(take.optString(field));
        Recorder.disk.execute(()->{
            try(InputStream in=getContentResolver().openInputStream(uri)){
                if(in==null)throw new IOException();
                ByteArrayOutputStream bytes=new ByteArrayOutputStream();
                byte[] buffer=new byte[8192];int len;
                while((len=in.read(buffer))!=-1){bytes.write(buffer,0,len);if(bytes.size()>32*1024*1024)throw new IOException();}
                byte[] wav=Preview.wav(bytes.toByteArray());
                File file=File.createTempFile("ab-",".wav",getCacheDir());
                try(FileOutputStream o=new FileOutputStream(file)){o.write(wav);}
                main.post(()->{
                    try{
                        if(id!=playId||isDestroyed())return;
                        player=new MediaPlayer();
                        player.setAudioAttributes(new AudioAttributes.Builder().setUsage(AudioAttributes.USAGE_MEDIA)
                            .setContentType(AudioAttributes.CONTENT_TYPE_MUSIC).build());
                        player.setDataSource(file.getAbsolutePath());
                        player.setOnCompletionListener(p->{if(id==playId)stopPlaying();});
                        player.setOnErrorListener((p,w,e)->{if(id==playId){stopPlaying();say("試聴できませんでした");}return true;});
                        player.setOnPreparedListener(p->{if(id==playId){p.start();btn.setText("■  停止");}});
                        player.prepareAsync();
                    }catch(Exception e){if(id==playId){stopPlaying();say("試聴できませんでした");}}
                    finally{file.delete();}
                });
            }catch(Exception e){main.post(()->{if(id==playId){stopPlaying();say("ファイルが読めません。端末のダウンロードを確認してください。");}});}
        });
    }
    private void sharePicker(JSONObject t){
        ArrayList<String> names=new ArrayList<>(Arrays.asList("原演奏と補正版を一緒に","原演奏  ·  MIDI","補正版  ·  MIDI"));
        ArrayList<String> fields=new ArrayList<>(Arrays.asList("both","raw","edit"));
        if(t.has("score")){names.add("コード付き楽譜  ·  MusicXML");fields.add("score");}
        if(t.has("preview")){names.add("試聴音声  ·  WAV");fields.add("preview");}
        new AlertDialog.Builder(this).setTitle("ファイルを共有").setItems(names.toArray(new String[0]),(dlg,n)->{
            String key=fields.get(n);
            ArrayList<Uri> uris=new ArrayList<>();
            if(key.equals("both")){uris.add(Uri.parse(t.optString("raw")));uris.add(Uri.parse(t.optString("edit")));}
            else uris.add(Uri.parse(t.optString(key)));
            String type=key.equals("score")?"application/vnd.recordare.musicxml+xml":key.equals("preview")?"audio/wav":"audio/midi";
            Intent send=new Intent(uris.size()>1?Intent.ACTION_SEND_MULTIPLE:Intent.ACTION_SEND);
            send.setType(type);
            if(uris.size()>1)send.putParcelableArrayListExtra(Intent.EXTRA_STREAM,uris);
            else send.putExtra(Intent.EXTRA_STREAM,uris.get(0));
            ClipData data=new ClipData("PianoPair",new String[]{type},new ClipData.Item(uris.get(0)));
            if(uris.size()>1)data.addItem(new ClipData.Item(uris.get(1)));
            send.setClipData(data);send.addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION);
            try{startActivity(Intent.createChooser(send,"共有するアプリを選択"));}catch(Exception e){say("共有できませんでした。ダウンロード内のファイルを確認してください。");}
        }).setNegativeButton("閉じる",null).show();
    }
    private SeekBar slider(LinearLayout box,String name,int min,int max,int value,String suffix){
        TextView caption=label("",15,INK,true);add(box,caption,14);
        SeekBar bar=new SeekBar(this);bar.setMin(min);bar.setMax(max);bar.setProgress(value);bar.setMinHeight(dp(40));
        caption.setText(name+"   "+value+suffix);
        bar.setOnSeekBarChangeListener(new SeekBar.OnSeekBarChangeListener(){
            public void onStartTrackingTouch(SeekBar b){}
            public void onStopTrackingTouch(SeekBar b){}
            public void onProgressChanged(SeekBar b,int v,boolean user){caption.setText(name+"   "+v+suffix);}
        });
        add(box,bar,1);return bar;
    }
    private Switch choice(LinearLayout column,String text,boolean value){
        Switch s=new Switch(this);s.setText(text);s.setTextSize(14);s.setTextColor(INK);s.setChecked(value);
        s.setMinHeight(dp(46));s.setSwitchPadding(dp(9));add(column,s,8);return s;
    }
    private void settings(){
        LinearLayout col=box(false);pad(col,22,10);
        SeekBar strength=slider(col,"タイミング補正",0,100,prefs.getInt("strength",35),"%");
        add(col,body("0%で補正なし。即興には35%がおすすめ。強くしても拍が曖昧な箇所はそのまま残します。"),0);
        SeekBar gap=slider(col,"演奏を区切る休止",3,90,prefs.getInt("gap",12),"秒");
        add(col,body("鍵盤とペダルを離してからの時間です。ピアノとの接続が切れたときも保存します。"),0);
        int bpm=prefs.getInt("tempo",0);
        Switch auto=choice(col,"テンポを自動推定",bpm==0);
        LinearLayout manual=box(false);add(col,manual,0);
        SeekBar speed=slider(manual,"テンポ指定",40,220,bpm==0?120:bpm," BPM");
        manual.setVisibility(bpm==0?View.GONE:View.VISIBLE);
        auto.setOnCheckedChangeListener((v,on)->manual.setVisibility(on?View.GONE:View.VISIBLE));
        Switch score=choice(col,"楽譜も保存する",prefs.getBoolean("score",false));
        add(col,body("推定コード付きのMusicXML。4/4拍子・16分音符単位の下書きで、中央のドを境に上下段へ分けます。"),0);
        Switch preview=choice(col,"試聴音声も保存する",prefs.getBoolean("preview",false));
        add(col,body("補正版の先頭を最大30秒、簡易ピアノ音源でWAVにします。"),0);
        add(col,label("画面を消して使うには",15,INK,true),21);
        add(col,body("待受中は通知が出ます。Galaxyで待受が途切れる場合は、アプリ情報の「バッテリー」で「制限なし」を選んでください。強制停止した場合は再度開いてください。"),6);
        add(col,button("アプリ情報を開く",SOFT,GREEN,v->appInfo()),10);
        add(col,body("端末内で処理します。マイクやインターネットは使いません。録音一覧は最新120件です。ファイルはダウンロードに残ります。"),13);
        add(col,body("PianoPair   1.0.0"),9);
        new AlertDialog.Builder(this).setTitle("録音設定").setView(scroll(col)).setNegativeButton("キャンセル",null)
            .setPositiveButton("保存",(d,i)->{
                prefs.edit().putInt("strength",strength.getProgress()).putInt("gap",gap.getProgress())
                    .putInt("tempo",auto.isChecked()?0:speed.getProgress()).putBoolean("score",score.isChecked())
                    .putBoolean("preview",preview.isChecked()).apply();refresh();
            }).show();
    }
}
