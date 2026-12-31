package jp.piyonakajima.pianopair;
import java.util.*;
import java.io.*;

/** All methods run on a single MIDI worker. Journals survive process death. */
final class Capture {
    static final class Take {
        final long time;
        final ArrayList<MidiFiles.Event> events = new ArrayList<>();
        final File path;
        long end;
        int notes;
        Take(File f,long t){ path=f; time=t; }
        static Take read(File f) throws IOException {
            try (DataInputStream in=new DataInputStream(new BufferedInputStream(new FileInputStream(f)))) {
                if(in.readInt()!=0x50503031)throw new IOException("bad format");
                Take t=new Take(f,in.readLong());
                while (true) {
                    try {
                        long us=in.readLong(); int size=in.readUnsignedByte();
                        if(size==0){ t.end=Math.max(t.end,us); break; }
                        if(size!=2&&size!=3)throw new IOException("bad event");
                        byte[] b=new byte[size];in.readFully(b);
                        t.events.add(new MidiFiles.Event(us,b));
                        if(on(b)) t.notes++;
                        t.end=us;
                    } catch(EOFException done){ t.end+=150000; break; }
                }
                return t;
            }
        }
    }
    private final File dir;
    private final int[][] held=new int[16][128];
    private final int[] pedal=new int[16];
    private final byte[][][] controls=new byte[16][131][];
    private int active;
    private long startNs;
    private Take take;
    private DataOutputStream out;
    long changedMs;
    boolean journalFailed;
    Capture(File dir){this.dir=dir;}
    boolean running(){return take!=null;}
    int count(){return take==null?0:take.notes;}
    long started(){return take==null?0:take.time;}
    static boolean on(byte[] b){return (b[0]&240)==144&&b[2]!=0;}
    boolean pedalDown(){for(int n:pedal)if(n>=64)return true;return false;}
    boolean holding(){
        if(active!=0)return true;
        for(int n:pedal) if(n>=64)return true;
        return false;
    }
    boolean[] keys() {
        boolean[] k=new boolean[128];
        for(int[] ch:held)for(int i=0;i<128;i++)k[i]|=ch[i]>0;
        return k;
    }
    void reset(){
        for(int[] ch:held)Arrays.fill(ch,0);
        for(byte[][] ch:controls)Arrays.fill(ch,null);
        active=0; Arrays.fill(pedal,0);
    }
    private void close(){
        if(out!=null)try{out.close();}catch(IOException e){journalFailed=true;}
        out=null;
    }
    private void add(byte[] b,long us) {
        take.end=Math.max(us,take.end);
        take.events.add(new MidiFiles.Event(take.end,b));
        if(out!=null)try{
            out.writeLong(take.end); out.writeByte(b.length); out.write(b);
            out.flush();
        }catch(IOException e){journalFailed=true;close();}
    }
    void receive(byte[] b,long stampNs,long nowMs,long wallTime){
        final int status=b[0]&240,ch=b[0]&15,k=b[1]&127;
        if(!running() && on(b)){
            startNs=stampNs;
            take=new Take(new File(dir,wallTime+"_"+UUID.randomUUID()+".take"),wallTime);
            journalFailed=false;
            try {
                out=new DataOutputStream(new BufferedOutputStream(new FileOutputStream(take.path)));
                out.writeInt(0x50503031);out.writeLong(wallTime);
            }catch(IOException e){journalFailed=true;close();}
            // Preserve a pedal already down at the first attack. Bank select precedes program.
            for(byte[][] channel:controls)for(byte[] prior:channel)if(prior!=null)add(prior,0);
        }
        if(status==176){
            if(k==64)pedal[ch]=b[2]&127;
            if(k==121){pedal[ch]=0;Arrays.fill(controls[ch],0,128,null);controls[ch][129]=null;}
            if(k>=123||k==120){for(int n:held[ch])active-=n;Arrays.fill(held[ch],0);}
            if(k<120)controls[ch][k]=b;
        }else if(status==192)controls[ch][128]=b;
        else if(status==224)controls[ch][129]=b;
        if(!running())return;
        boolean activity=false;
        if(on(b)){
            take.notes++;held[ch][k]++;active++;activity=true;
        }else if(status==128||status==144){
            if(held[ch][k]>0){held[ch][k]--;active--;activity=true;}
        }else if(status==176&&(k==64||k==66||k==120||k==121||k>=123)){
            activity=true;
        }
        // Clock and unrelated continuous controllers cannot keep an idle take open.
        if(activity)changedMs=nowMs;
        add(b,Math.max(0,(stampNs-startNs)/1000));
    }
    boolean due(long nowMs,int gapSec){
        if(!running())return false;
        return nowMs-changedMs >= (holding()?Math.max(120,gapSec):gapSec)*1000L;
    }
    Take finish(long nowNs){
        if(!running())return null;
        Take ready=take;
        if(holding())ready.end=Math.max(ready.end,(nowNs-startNs)/1000);
        if(out!=null)try{out.writeLong(ready.end);out.writeByte(0);}catch(IOException e){journalFailed=true;}
        close();take=null;
        for(int[] ch:held)Arrays.fill(ch,0);
        active=0;
        return ready;
    }
}
