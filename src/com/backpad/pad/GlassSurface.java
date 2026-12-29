package com.backpad.pad;

import android.graphics.Canvas;
import android.graphics.ColorFilter;
import android.graphics.LinearGradient;
import android.graphics.Paint;
import android.graphics.PixelFormat;
import android.graphics.Rect;
import android.graphics.RectF;
import android.graphics.RuntimeShader;
import android.graphics.Shader;
import android.graphics.drawable.Drawable;
import android.os.Build;

/** Glass finish for the session card and the crop editor toolbar. */
final class GlassSurface extends Drawable {
    private static final String OPTICS =
            "uniform float2 size; uniform float radius;"
            + "half4 main(float2 pixel) {"
            + " float2 p = pixel - size * .5;"
            + " float2 q = abs(p) - size * .5 + radius;"
            + " float d = length(max(q,0.0)) + min(max(q.x,q.y),0.0) - radius;"
            + " float rim = 1.0 - smoothstep(0.0, 9.0, abs(d));"
            + " float2 n = normalize(p / size + float2(.0001));"
            + " float2 uv = (pixel - n * rim * 12.0) / size;"
            + " float blue = exp(-7.0 * dot(uv - float2(.17,.17), uv - float2(.17,.17)));"
            + " float mint = exp(-9.0 * dot(uv - float2(.94,.68), uv - float2(.94,.68)));"
            + " half3 c = half3(.052,.075,.114) + half3(.12,.21,.34)*blue + half3(.065,.24,.22)*mint;"
            + " c += half3(.20,.29,.34) * rim * (.36 - .28*n.y);"
            + " return half4(c,1.0); }";

    private final Paint paint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final RectF shape = new RectF();
    private final float radius;
    private final float stroke;
    private Shader fill;
    private Shader fallback;
    private Shader edge;

    GlassSurface(float radius, float stroke) {
        this.radius = radius;
        this.stroke = stroke;
    }

    @Override protected void onBoundsChange(Rect bounds) {
        if (bounds.isEmpty()) return;
        shape.set(bounds);
        shape.inset(stroke / 2, stroke / 2);
        if (Build.VERSION.SDK_INT >= 33) {
            try {
                RuntimeShader optics = new RuntimeShader(OPTICS);
                optics.setFloatUniform("size", bounds.width(), bounds.height());
                optics.setFloatUniform("radius", radius);
                fill = optics;
            } catch (IllegalArgumentException error) {
                fill = null;
            }
        }
        fallback = new LinearGradient(0, 0, bounds.width(), bounds.height(),
                new int[]{0xff293f60, 0xff17243b, 0xff143835}, null, Shader.TileMode.CLAMP);
        edge = new LinearGradient(0, 0, bounds.width(), bounds.height(),
                new int[]{0xaecceaff, 0x39809cc2, 0x668adfd2}, null, Shader.TileMode.CLAMP);
    }

    @Override public void draw(Canvas canvas) {
        if (fallback == null) return;
        paint.setStyle(Paint.Style.FILL);
        paint.setShader(canvas.isHardwareAccelerated() && fill != null ? fill : fallback);
        canvas.drawRoundRect(shape, radius, radius, paint);
        paint.setStyle(Paint.Style.STROKE);
        paint.setStrokeWidth(stroke);
        paint.setShader(edge);
        canvas.drawRoundRect(shape, radius, radius, paint);
        paint.setShader(null);
    }

    @Override public void setAlpha(int alpha) { paint.setAlpha(alpha); invalidateSelf(); }
    @Override public void setColorFilter(ColorFilter filter) { paint.setColorFilter(filter); invalidateSelf(); }
    @Override public int getOpacity() { return PixelFormat.TRANSLUCENT; }
}
