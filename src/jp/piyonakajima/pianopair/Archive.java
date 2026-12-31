package jp.piyonakajima.pianopair;

import android.content.*;
import android.net.Uri;
import android.provider.MediaStore;
import android.os.Environment;
import java.io.*;
import java.text.SimpleDateFormat;
import java.util.*;
import org.json.*;

/** Use scoped shared storage. Never overwrite or delete previously exported files. */
final class Archive {
    static final String FOLDER=Environment.DIRECTORY_DOWNLOADS+"/PianoPair/";
    private final Context c;
    private final SharedPreferences prefs;
    private final ContentResolver cr;
    Archive(Context c){this.c=c; cr=c.getContentResolver();prefs=Recorder.prefs(c);}
    static JSONArray list(Context c){
        try{return new JSONArray(Recorder.prefs(c).getString("takes","[]"));}
        catch(JSONException e){return new JSONArray();}
    }
    private Uri stage(String name,String mime,byte[] bytes) throws Exception {
        ContentValues v=new ContentValues();
        v.put(MediaStore.MediaColumns.DISPLAY_NAME,name);
        v.put(MediaStore.MediaColumns.MIME_TYPE,mime);
        v.put(MediaStore.MediaColumns.RELATIVE_PATH,FOLDER);
        v.put(MediaStore.MediaColumns.IS_PENDING,1);
        Uri uri=cr.insert(MediaStore.Downloads.EXTERNAL_CONTENT_URI,v);
        if(uri==null)throw new IOException("storage unavailable");
        try(OutputStream s=cr.openOutputStream(uri,"w")){
            if(s==null)throw new IOException("missing stream");
            s.write(bytes);
        }catch(Exception e){discard(uri);throw e;}
        return uri;
    }
    private void publish(Uri uri) throws IOException {
        ContentValues v=new ContentValues();v.put(MediaStore.MediaColumns.IS_PENDING,0);
        if(cr.update(uri,v,null,null)!=1)throw new IOException("not published");
    }
    private void discard(Uri uri){
        if(uri!=null)try{cr.delete(uri,null,null);}catch(Exception ignored){}
    }
    private Uri extra(String name,String mime,byte[] bytes) throws Exception {
        Uri u=stage(name,mime,bytes);
        try{publish(u);return u;}catch(Exception e){discard(u);throw e;}
    }
    void recover(File[] files){
        if(files==null)return;
        Arrays.sort(files);
        for(File f:files){
            if(!f.isFile())continue;
            try{
                Capture.Take t=Capture.Take.read(f);
                if(t.notes==0){f.delete();continue;}
                save(t,true);
            }catch(Exception ex){warn("前回の演奏が未保存です。空き容量を確認して再試行してください。");}
        }
    }
    void warn(String s){prefs.edit().putString("warning",s).apply();}
    private void remember(JSONObject info) throws JSONException {
        JSONArray arr=list(c),out=new JSONArray();
        out.put(info);
        for(int i=0;i<arr.length()&&out.length()<120;i++){
            JSONObject old=arr.optJSONObject(i);
            if(old!=null&&!old.getString("id").equals(info.getString("id")))out.put(old);
        }
        prefs.edit().putString("takes",out.toString()).commit();
    }
    void save(Capture.Take t,boolean recovered) throws Exception{
        String id=t.path.getName();
        JSONArray prev=list(c);
        for(int i=0;i<prev.length();i++){
            if(id.equals(prev.getJSONObject(i).optString("id"))){ t.path.delete();return; }
        }
        int strength=prefs.getInt("strength",35);
        int tempo=prefs.getInt("tempo",0);
        MidiFiles.Result result=MidiFiles.render(t.events,t.end,strength,tempo);
        String base="PP_"+new SimpleDateFormat("yyyyMMdd_HHmmss_SSS",Locale.US).format(new Date(t.time));
        Uri first=null,second=null;
        try{
            first=stage(base+"_Original.mid","audio/midi",result.original);
            second=stage(base+"_Polished.mid","audio/midi",result.polished);
            publish(first);publish(second);
        }catch(Exception e){discard(first);discard(second);throw e;}
        JSONObject info=new JSONObject().put("id",id).put("name",base).put("time",t.time)
            .put("us",t.end).put("notes",result.notes).put("bpm",result.bpm)
            .put("strength",strength).put("tempo",tempo).put("raw",first.toString())
            .put("edit",second.toString()).put("rescued",recovered);
        remember(info);
        t.path.delete();
        boolean failed=false;
        if(prefs.getBoolean("score",false)){
            try{info.put("score",extra(base+".musicxml","application/vnd.recordare.musicxml+xml",Score.musicXml(t.events,result.bpm)).toString());}
            catch(Exception e){failed=true;}
        }
        if(prefs.getBoolean("preview",false)){
            try{info.put("preview",extra(base+"_Preview.wav","audio/wav",Preview.wav(result.polished)).toString());}
            catch(Exception e){failed=true;}
        }
        if(info.has("score")||info.has("preview"))remember(info);
        if(failed)warn("MIDIは2本とも保存しました。楽譜または試聴音声の作成に失敗しました。");
    }
}
