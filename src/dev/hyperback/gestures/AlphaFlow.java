package dev.hyperback.gestures;
import android.content.Context;
import android.graphics.*;
import java.io.*;
import static java.lang.Math.*;

final class AlphaFlow {
    private final Paint paint=new Paint(7);
    private final RectF dst=new RectF();
    private Bitmap bubble, atlas;
    private static java.lang.ref.WeakReference<Bitmap> cached=new java.lang.ref.WeakReference<>(null);
    private static final java.util.concurrent.atomic.AtomicBoolean loading=new java.util.concurrent.atomic.AtomicBoolean();
    private static synchronized Bitmap optics(Context ctx)throws IOException{
        Bitmap b=cached.get();
        if(b==null){
            try(InputStream in=ctx.getAssets().open("alpha-motion/optics.png")){
                BitmapFactory.Options opts=new BitmapFactory.Options();
                opts.inScaled=false;
                b=BitmapFactory.decodeStream(in,null,opts);
            }
            if(b==null||b.getWidth()!=3600||b.getHeight()!=1060)throw new IOException("Invalid optics atlas");
            cached=new java.lang.ref.WeakReference<>(b);
        }
        return b;
    }
    static void warmUp(Context host){
        if(android.os.Build.VERSION.SDK_INT<33||!loading.compareAndSet(false,true))return;
        new Thread(()->{
            try{ optics(host.createPackageContext("dev.hyperback.gestures",0)).prepareToDraw(); }
            catch(Exception e){android.util.Log.w("HyperBack","Optics preload",e);}
            finally{loading.set(false);}
        },"AlphaOptics").start();
    }
    private RuntimeShader shader;
    private int mode=-1, lastW, lastH, lastTint;
    private boolean failed;
    private Bitmap bitmap(Context ctx,String name)throws IOException{
        try(InputStream stream=ctx.getAssets().open("alpha-motion/"+name+".webp")){
            Bitmap b=BitmapFactory.decodeStream(stream);
            if(b==null)throw new IOException(name);
            return b;
        }
    }
    boolean draw(Context host,Canvas c,int w,int h,int kind,float level,float time,int tint){
        if(failed||!c.isHardwareAccelerated())return false;
        try{
            if(mode!=kind){
                Context ctx=host.createPackageContext("dev.hyperback.gestures",0);
                try(InputStream in=ctx.getAssets().open(kind==2?"alpha-motion/battery.sksl":"alpha-motion/liquid.sksl")){
                    shader=new RuntimeShader(new String(in.readAllBytes(),java.nio.charset.StandardCharsets.UTF_8));
                }
                if(kind!=2){
                    bubble=bitmap(ctx,"bubble");
                    atlas=optics(ctx);
                    BitmapShader input=new BitmapShader(atlas,Shader.TileMode.CLAMP,Shader.TileMode.CLAMP);
                    input.setFilterMode(BitmapShader.FILTER_MODE_LINEAR);
                    shader.setInputBuffer("optics",input);
                }
                mode=kind; lastW=lastH=lastTint=0;
            }
            if(lastW!=w||lastH!=h){
                shader.setFloatUniform("size",(float)w,(float)h);
                lastW=w; lastH=h;
            }
            shader.setFloatUniform("time",time);
            shader.setFloatUniform("fillLevel",level);
            if(lastTint!=tint){
                shader.setFloatUniform("dye",Color.red(tint)/255f,Color.green(tint)/255f,Color.blue(tint)/255f);
                lastTint=tint;
            }
            paint.setShader(shader);paint.setAlpha(255);
            c.drawRect(0,0,w,h,paint);
            paint.setShader(null);
            if(kind==2)return true;
            float unit=min(w,h),travel=h*level-min(.09f*unit,.8f*h*level);
            float calm=Math.max(0f,Math.min(1f,(level-.92f)/.08f));
            for(int i=0;i<20;i++){
                if(i>=9 && calm>=1f)break;
                float age=(i*.618034f+time*(i%3==0?2:1)/15f)%1;
                float x=w*(.06f+.88f*((i*.381966f)%1)+.017f*(float)sin(time*2*PI/15+i+age*6.28)+.009f*(float)cos(age*12.56+i));
                float y=h-age*travel;
                float radius=unit*(.004f+.016f*(float)pow((i*.717f)%1,2));
                if(y-radius<h-travel)continue;
                paint.setAlpha((int)((245-(i<9?61:245)*calm)*min(1.,sin(age*PI)*3.)));
                dst.set(x-radius,y-radius,x+radius,y+radius);
                c.drawBitmap(bubble,null,dst,paint);
            }
            return true;
        }catch(Exception | LinkageError e){failed=true;android.util.Log.w("HyperBack","Charging shader fallback",e);return false;}
    }
}
