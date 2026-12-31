package jp.piyonakajima.pianopair;
import org.junit.Test;
import static org.junit.Assert.*;
import org.junit.runner.RunWith;
import org.robolectric.*;
import org.robolectric.android.controller.*;
import org.robolectric.annotation.*;
import org.robolectric.shadows.*;
import android.view.*;
import android.content.*;
import android.app.*;
import android.widget.*;
import android.graphics.*;
import java.io.*;
import org.json.*;
@RunWith(RobolectricTestRunner.class)
@Config(sdk=35,qualifiers="ja-rJP-w375dp-h840dp-mdpi")
@GraphicsMode(GraphicsMode.Mode.NATIVE)
public class UiCheck{
    static View find(View v,String s){
        if(v instanceof TextView&&s.contentEquals(((TextView)v).getText()))return v;
        if(v instanceof ViewGroup){ViewGroup b=(ViewGroup)v;for(int i=0;i<b.getChildCount();i++){View f=find(b.getChildAt(i),s);if(f!=null)return f;}}
        return null;
    }
    static void shot(MainActivity a,String name)throws Exception{
        View v=a.getWindow().getDecorView();
        int w=a.getResources().getDisplayMetrics().widthPixels;
        int h=a.getResources().getDisplayMetrics().heightPixels;
        v.measure(View.MeasureSpec.makeMeasureSpec(w,1073741824),View.MeasureSpec.makeMeasureSpec(h,1073741824));
        v.layout(0,0,w,h);
        Bitmap b=Bitmap.createBitmap(w,h,Bitmap.Config.ARGB_8888);
        v.draw(new Canvas(b));
        try(FileOutputStream f=new FileOutputStream("build/"+name+".png")){b.compress(Bitmap.CompressFormat.PNG,100,f);}
    }
    @Test public void launch()throws Exception{
        try(ActivityController<MainActivity> ctl=Robolectric.buildActivity(MainActivity.class).setup()){
            MainActivity a=ctl.get();View root=a.getWindow().getDecorView();
            assertNotNull(find(root,"ピアノを探す"));shot(a,"narrow");
            assertTrue(find(root,"設定").performClick());
            AlertDialog d=ShadowAlertDialog.getLatestAlertDialog();
            assertTrue(d.isShowing());d.getButton(-1).performClick();
            ShadowLooper.idleMainLooper();
            assertEquals(35,Recorder.prefs(a).getInt("strength",-1));
        }
    }
    @Test @Config(qualifiers="ja-rJP-w790dp-h830dp-mdpi")public void fold()throws Exception{
        Context c=RuntimeEnvironment.getApplication();
        Recorder.prefs(c).edit().putString("name","MD-BT01").putString("mac","00:01:02:03:04:05").putString("takes","[{\"time\":1798500000000,\"us\":32500000,\"notes\":123,\"bpm\":112.5,\"strength\":35,\"tempo\":0},{\"time\":1798400000000,\"us\":36200000,\"notes\":101,\"bpm\":98.1,\"strength\":25,\"tempo\":0}]").commit();
        try(ActivityController<MainActivity> ctl=Robolectric.buildActivity(MainActivity.class).setup()){
            MainActivity a=ctl.get();View root=a.getWindow().getDecorView();
            assertNotNull(find(root,"待受を開始"));shot(a,"wide");
            assertTrue(find(root,"共有する").performClick());
            assertTrue(ShadowAlertDialog.getLatestAlertDialog().isShowing());
        }
    }
    public static final class FilesProvider extends ContentProvider{
        int seq,failAt; java.util.Map<android.net.Uri,ContentValues> table=new java.util.HashMap<>();
        java.util.Map<android.net.Uri,File> paths=new java.util.HashMap<>();
        public boolean onCreate(){return true;}
        public android.net.Uri insert(android.net.Uri source,ContentValues values){
            if(++seq==failAt)throw new IllegalStateException("simulate failed pair");
            assertEquals(android.provider.MediaStore.Downloads.EXTERNAL_CONTENT_URI,source);
            assertEquals("Download/PianoPair/",values.getAsString("relative_path"));assertEquals(1,(int)values.getAsInteger("is_pending"));
            android.net.Uri u=ContentUris.withAppendedId(source,seq);
            table.put(u,new ContentValues(values));
            paths.put(u,new File(getContext().getCacheDir(),values.getAsString("_display_name")));
            return u;
        }
        public int delete(android.net.Uri u,String s,String[] a){table.remove(u);paths.remove(u).delete();return 1;}
        public int update(android.net.Uri u,ContentValues v,String s,String[] a){table.get(u).putAll(v);return 1;}
        public android.database.Cursor query(android.net.Uri u,String[] p,String s,String[] a,String o){return null;}
        public String getType(android.net.Uri u){return table.get(u).getAsString("mime_type");}
        public android.os.ParcelFileDescriptor openFile(android.net.Uri u,String mode)throws FileNotFoundException{
            return android.os.ParcelFileDescriptor.open(paths.get(u),android.os.ParcelFileDescriptor.parseMode(mode));
        }
    }
    @Test public void savesBothAndRecovers()throws Exception{
        Context c=RuntimeEnvironment.getApplication();
        FilesProvider provider=Robolectric.buildContentProvider(FilesProvider.class).create("media").get();
        ShadowContentResolver.registerProviderInternal("media",provider);
        Capture capture=new Capture(c.getFilesDir());
        for(int j=0;j<10;j++){
            long t=500*j+(j==4?31:0);
            capture.receive(new byte[]{(byte)144,60,88},t*1000000,t,t+1798000000000L);
            capture.receive(new byte[]{(byte)128,60,0},(t+200)*1000000,t+200,t+200+1798000000000L);
        }
        Capture.Take t=capture.finish(5000000000L);
        assertTrue(t.path.isFile());
        Archive archive=new Archive(c);provider.failAt=2;
        try{archive.save(t,false);fail("failed pair was accepted");}catch(IllegalStateException expected){}
        assertEquals(0,provider.table.size());assertTrue(t.path.isFile());
        archive.recover(new File[]{t.path});assertFalse(t.path.exists());
        assertEquals(2,provider.table.size());assertEquals(1,Archive.list(c).length());
        JSONObject record=Archive.list(c).getJSONObject(0);
        assertTrue(record.getBoolean("rescued"));
        for(android.net.Uri u:provider.table.keySet()){
            assertEquals(0,(int)provider.table.get(u).getAsInteger("is_pending"));
            assertTrue(provider.paths.get(u).length()>40);
            java.nio.file.Files.copy(provider.paths.get(u).toPath(),new File("build/"+provider.paths.get(u).getName()).toPath(),java.nio.file.StandardCopyOption.REPLACE_EXISTING);
        }
        Recorder.prefs(c).edit().putBoolean("score",true).putBoolean("preview",true).commit();
        capture.receive(new byte[]{(byte)144,60,55},0,0,1798000050000L);
        capture.receive(new byte[]{(byte)128,60,0},1000000000L,1000,1798000051000L);
        archive.save(capture.finish(2000000000L),false);
        assertEquals(6,provider.table.size());assertEquals(2,Archive.list(c).length());
        assertTrue(Archive.list(c).getJSONObject(0).has("score"));
        assertTrue(Archive.list(c).getJSONObject(0).has("preview"));
    }
    @Test public void serviceRuns()throws Exception{
        Application app=RuntimeEnvironment.getApplication();
        org.robolectric.shadow.api.Shadow.<ShadowApplication>extract(app).grantPermissions("android.permission.BLUETOOTH_SCAN","android.permission.BLUETOOTH_CONNECT","android.permission.POST_NOTIFICATIONS","android.permission.FOREGROUND_SERVICE","android.permission.FOREGROUND_SERVICE_CONNECTED_DEVICE");
        Recorder.prefs(app).edit().putString("mac","00:01:02:03:04:05").putBoolean("armed",true).commit();
        ServiceController<Recorder> ctl=Robolectric.buildService(Recorder.class).create();
        Recorder rec=ctl.get();
        assertTrue(Recorder.alive());assertEquals(Service.START_STICKY,rec.onStartCommand(new Intent(app,Recorder.class),0,1));
        assertEquals(Service.START_NOT_STICKY,rec.onStartCommand(new Intent(app,Recorder.class).setAction(Recorder.STOP),0,2));
        assertFalse(Recorder.prefs(app).getBoolean("armed",true));
        ctl.destroy();assertFalse(Recorder.alive());
    }
}
