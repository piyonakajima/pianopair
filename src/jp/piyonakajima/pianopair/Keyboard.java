package jp.piyonakajima.pianopair;
import android.content.Context;
import android.graphics.*;
import android.view.View;
import java.util.*;
final class Keyboard extends View{
    private final Paint paint=new Paint(Paint.ANTI_ALIAS_FLAG);
    private boolean[] active=new boolean[128];
    Keyboard(Context c){super(c);setImportantForAccessibility(IMPORTANT_FOR_ACCESSIBILITY_NO);}
    void display(boolean[] next){
        if(Arrays.equals(active,next))return;
        active=next;invalidate();
    }
    private boolean black(int n){return (0x54a&(1<<(n%12)))!=0;}
    @Override protected void onDraw(Canvas c){
        float step=getWidth()/52f,h=getHeight(),gap=Math.min(1.7f,.16f*step);
        for(int pass=0;pass<2;pass++){
            int pos=0;
            for(int i=21;i<=108;i++){
                float x=pos*step;
                if(black(i)){
                    if(pass==1){
                        paint.setColor(active[i]?0xffff9169:0xff103833);
                        c.drawRoundRect(x-.33f*step,0,x+.33f*step,.61f*h,step*.1f,step*.1f,paint);
                    }
                }else{
                    if(pass==0){
                        paint.setColor(active[i]?0xffff9569:0xffe5f1e9);
                        c.drawRoundRect(x+gap*.5f,0,x+step-gap*.5f,h,step*.17f,step*.17f,paint);
                        if(i==60){
                            paint.setColor(0xff197769);
                            c.drawCircle(x+step*.5f,h*.84f,.22f*step,paint);
                        }
                    }
                    pos++;
                }
            }
        }
    }
}
