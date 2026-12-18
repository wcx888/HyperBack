package dev.hyperback.gestures;

import android.graphics.*;
import android.content.Context;
import static java.lang.Math.*;

/** Shared by live views and previews. A static frame uses the same optics as a moving frame. */
final class GlassV3 {
    private final AlphaFlow[] effects=new AlphaFlow[3];
    private final Paint paint=new Paint(Paint.ANTI_ALIAS_FLAG);
    private int tint,from,to,mode=-1;
    private float f,change,last;
    private Shader gradient;
    private int gradientTint,gradientHeight;
    private final Path clip=new Path();

    void draw(Context host,Canvas c,int width,int height,int kind,int level,float amount,float t,boolean still,boolean dim){
        if(width<=0||height<=0)return;
        int target=level<20?0xffff3622:level<60?0xff008cff:kind==2?0xff20ff54:0xff00ff95;
        if(still||kind!=mode||t<last){from=to=tint=target;f=amount;change=t;mode=kind;}
        if(to!=target){from=tint;to=target;change=t;}
        float z=min(1f,max(0f,(t-change)/.42f));
        tint=ColorUtils.mix(from,to,z*z*(3-2*z));
        f+=(amount-f)*(1-(float)exp(-max(0,t-last)*4));
        if(abs(f-amount)<.0002f||kind==0)f=amount;
        f=min(1f,max(0f,f));
        last=t;
        int save=c.save();
        try {
            if(dim){c.drawColor(Color.BLACK);c.saveLayerAlpha(0,0,width,height,94);}
            if(android.os.Build.VERSION.SDK_INT>=33 && c.isHardwareAccelerated()){
                if(effects[kind]==null)effects[kind]=new AlphaFlow();
                if(effects[kind].draw(host,c,width,height,kind,f,t,tint))return;
            }
            compatible(c,width,height,kind);
        } finally { c.restoreToCount(save); }
    }

    // Software canvases and Android 12 lack RuntimeShader. Preserve level and geometry.
    private void compatible(Canvas c,int w,int h,int kind){
        c.drawColor(Color.BLACK);
        if(gradient==null||gradientTint!=tint||gradientHeight!=h){
            gradientTint=tint;gradientHeight=h;
            gradient=new LinearGradient(0,0,0,h,ColorUtils.mix(Color.BLACK,tint,.19f),
                ColorUtils.mix(Color.BLACK,tint,.72f),Shader.TileMode.CLAMP);
        }
        if(kind!=2){
            paint.setShader(gradient);
            c.drawRect(0,h*(1-f),w,h,paint);
            paint.setShader(null);return;
        }
        paint.setColor(0xffa4afb2);
        c.drawRoundRect(.94f*w,.36f*h,.996f*w,.64f*h,w*.016f,w*.016f,paint);
        paint.setStyle(Paint.Style.STROKE);paint.setStrokeWidth(.006f*w);
        c.drawRoundRect(.01f*w,.016f*h,.96f*w,.984f*h,w*.084f,w*.084f,paint);
        for(int i=0;i<10;i++){
            float x=(31+i*88)*w/976f,r=.038f*w;
            clip.rewind();
            clip.addRoundRect(x,.045f*h,x+.086f*w,.955f*h,r,r,Path.Direction.CW);
            int save=c.save();
            c.clipPath(clip);
            paint.setStyle(Paint.Style.FILL);paint.setShader(gradient);
            c.drawRect(x,h*(.955f-.91f*min(1f,max(0f,10*f-i))),x+.086f*w,h,paint);
            c.restoreToCount(save);
            paint.setShader(null);paint.setStyle(Paint.Style.STROKE);
            paint.setStrokeWidth(.002f*w);paint.setColor(0x90e2fff9);
            c.drawPath(clip,paint);
        }
        paint.setStyle(Paint.Style.FILL);
    }
    private static class ColorUtils {
        static int mix(int a,int b,float f){
            return Color.rgb(round(Color.red(a)*(1-f)+Color.red(b)*f),
                round(Color.green(a)*(1-f)+Color.green(b)*f),round(Color.blue(a)*(1-f)+Color.blue(b)*f));
        }
    }
}
