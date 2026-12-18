package dev.hyperback.gestures;

import android.graphics.*;
import android.graphics.drawable.Drawable;
import android.view.View;

/** Draws the settings background and the shared surface behind each group of rows. */
final class GlassSurface extends Drawable {
    private static final String SOURCE = """
        uniform float2 origin;
        uniform float2 size;
        uniform float2 scene;
        uniform float2 imageSize;
        uniform shader wallpaper;
        uniform float radius;
        uniform float amount;
        uniform float density;

        float3 backdrop(float2 p) {
            float scale=max(scene.x/imageSize.x,scene.y/imageSize.y);
            return wallpaper.eval((p-scene*.5)/scale+imageSize*.5).rgb;
        }

        float distanceToCapsule(float2 v,float2 halfSize,float r) {
            float2 q=abs(v)-halfSize+r;
            return length(max(q,0.))+min(max(q.x,q.y),0.)-r;
        }

        float2 edgeNormal(float2 v,float2 halfSize,float r) {
            float2 q=abs(v)-halfSize+r;
            float2 axis=q.x>q.y ? float2(1.,0.) : float2(0.,1.);
            float2 diagonal=max(q,0.);
            float2 direction=max(q.x,q.y)>0. ? normalize(diagonal+float2(.0001)) : axis;
            return direction*sign(v+float2(.0001));
        }

        float refraction(float distance,float height) {
            float x=clamp(1.+distance/height,0.,1.);
            return 1.-sqrt(max(0.,1.-x*x));
        }

        float3 softenedScene(float2 p,float blur) {
            return backdrop(p)*.40+(backdrop(p+float2(blur,0.))+backdrop(p-float2(blur,0.))
                +backdrop(p+float2(0.,blur))+backdrop(p-float2(0.,blur)))*.15;
        }

        half4 main(float2 p) {
            if (amount < .5) return half4(half3(backdrop(origin+p)),1.);
            float2 halfSize=size*.5;
            float2 v=p-halfSize;
            float r=min(radius,min(halfSize.x,halfSize.y));
            float sd=distanceToCapsule(v,halfSize,r);
            float2 normal=edgeNormal(v,halfSize,r);
            float depth=max(0.,-sd/density);
            float curve=refraction(sd,18.*density);
            float2 samplePoint=origin+p-normal*curve*27.*density;
            float3 glass=depth>19. ? backdrop(samplePoint) : softenedScene(samplePoint,mix(5.,2.5,curve)*density);
            if (curve > .05) {
                float2 split=normal*(2.4*curve*density);
                glass.r=mix(glass.r,backdrop(samplePoint+split).r,.58);
                glass.b=mix(glass.b,backdrop(samplePoint-split).b,.58);
            }

            float3 neutral=float3(dot(glass,float3(.2126,.7152,.0722)));
            glass=clamp(glass+(glass-neutral)*.20,0.,1.);
            float vertical=clamp(p.y/size.y,0.,1.);
            float3 material=mix(glass,float3(.95,.99,1.),mix(.155,.065,vertical));

            float light=dot(normal,normalize(float2(-.62,-1.)));
            float lit=smoothstep(-.12,.95,light);
            float rim=exp(-abs(depth-.75)*1.55);
            float shoulder=exp(-abs(depth-3.0)*.55);
            float bevel=exp(-abs(depth-7.0)*.21);
            float bounce=smoothstep(.26,.93,-light);
            material=mix(material,float3(.35,.66,.86),bevel*bounce*.18);
            material=mix(material,float3(.67,.94,1.),shoulder*(.19+.28*bounce));
            material=mix(material,float3(.97,1.,1.),rim*(.17+.79*lit));
            material=mix(material,float3(.82,.96,1.),bevel*lit*.18);
            return half4(half3(material),1.);
        }
        """;

    private static Bitmap wallpaper;
    private final View owner;
    private final float radius;
    private final boolean backdrop;
    private final Paint paint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final int[] location = new int[2];
    private final int[] pageLocation = new int[2];
    private final RectF frame = new RectF();
    private RuntimeShader shader;
    private boolean shaderFailed;
    private Shader fallback;
    @Override protected void onBoundsChange(Rect bounds) { fallback = null; }

    private static synchronized Bitmap loadWallpaper(View owner) {
        if (wallpaper == null) {
            BitmapFactory.Options options = new BitmapFactory.Options();
            options.inSampleSize = 2;
            wallpaper = BitmapFactory.decodeResource(owner.getResources(),R.drawable.settings_gradient,options);
        }
        return wallpaper;
    }

    GlassSurface(View owner,float radius,boolean backdrop) {
        this.owner = owner;
        this.radius = radius;
        this.backdrop = backdrop;
    }

    @Override public void draw(Canvas canvas) {
        if (getBounds().isEmpty()) return;
        frame.set(getBounds());
        if (android.os.Build.VERSION.SDK_INT >= 33 && canvas.isHardwareAccelerated() && !shaderFailed) {
            try {
                if (shader == null) {
                    Bitmap bitmap = loadWallpaper(owner);
                    if (bitmap == null) throw new IllegalStateException("Settings wallpaper unavailable");
                    BitmapShader image = new BitmapShader(bitmap,Shader.TileMode.CLAMP,Shader.TileMode.CLAMP);
                    image.setFilterMode(BitmapShader.FILTER_MODE_LINEAR);
                    RuntimeShader surface = new RuntimeShader(SOURCE);
                    surface.setInputShader("wallpaper",image);
                    surface.setFloatUniform("imageSize",bitmap.getWidth(),bitmap.getHeight());
                    shader = surface;
                }
                View page = backdrop ? owner : settingsPage();
                if (backdrop) {
                    shader.setFloatUniform("origin",-frame.left,-frame.top);
                } else {
                    owner.getLocationInWindow(location);
                    page.getLocationInWindow(pageLocation);
                    shader.setFloatUniform("origin",location[0]-pageLocation[0]-frame.left,
                            location[1]-pageLocation[1]-frame.top);
                }
                shader.setFloatUniform("size",frame.width(),frame.height());
                shader.setFloatUniform("scene",Math.max(1,page.getWidth()),Math.max(1,page.getHeight()));
                shader.setFloatUniform("radius",radius);
                shader.setFloatUniform("amount",backdrop ? 0 : 1);
                shader.setFloatUniform("density",owner.getResources().getDisplayMetrics().density);
                paint.setShader(shader);
            } catch (RuntimeException error) {
                shaderFailed = true;
                android.util.Log.w("HyperBack","Settings glass shader unavailable",error);
            }
        }
        if (shader == null || shaderFailed || !canvas.isHardwareAccelerated()) {
            if (fallback == null && backdrop) {
                Bitmap bitmap = loadWallpaper(owner);
                if (bitmap != null) {
                    BitmapShader image = new BitmapShader(bitmap,Shader.TileMode.CLAMP,Shader.TileMode.CLAMP);
                    float scale = Math.max(frame.width()/bitmap.getWidth(),frame.height()/bitmap.getHeight());
                    Matrix matrix = new Matrix();
                    matrix.setScale(scale,scale);
                    matrix.postTranslate(frame.centerX()-bitmap.getWidth()*scale/2,
                            frame.centerY()-bitmap.getHeight()*scale/2);
                    image.setLocalMatrix(matrix);
                    paint.setFilterBitmap(true);
                    fallback = image;
                }
            }
            if (fallback == null) fallback = new LinearGradient(frame.left,frame.top,frame.right,frame.bottom,
                    backdrop ? new int[]{0xffddf4ff,0xffa9d9ed,0xffc9d3f5}
                            : new int[]{0xffeefaff,0xffb9dff1,0xffdce2fa},
                    null,Shader.TileMode.CLAMP);
            paint.setShader(fallback);
        }
        canvas.drawRoundRect(frame,radius,radius,paint);
    }

    private View settingsPage() {
        for (android.view.ViewParent parent = owner.getParent(); parent instanceof View view; parent = view.getParent()) {
            if (view.getBackground() instanceof GlassSurface surface && surface.backdrop) return view;
        }
        return owner.getRootView();
    }

    @Override public void getOutline(Outline outline) {
        outline.setRoundRect(getBounds(),radius);
        outline.setAlpha(.32f);
    }

    @Override public void setAlpha(int alpha) { paint.setAlpha(alpha); invalidateSelf(); }
    @Override public void setColorFilter(ColorFilter filter) { paint.setColorFilter(filter); invalidateSelf(); }
    @Override public int getOpacity() { return PixelFormat.TRANSLUCENT; }
}
