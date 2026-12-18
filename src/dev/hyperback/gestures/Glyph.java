package dev.hyperback.gestures;

import android.content.Context;
import android.graphics.Canvas;
import android.graphics.Paint;
import android.graphics.Path;
import android.view.View;

final class Glyph extends View {
    static final int NEXT = 3;
    private final Paint ink = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Path outline = new Path();

    Glyph(Context context,int icon,int color) {
        super(context);
        setImportantForAccessibility(IMPORTANT_FOR_ACCESSIBILITY_NO);
        ink.setColor(color);
        ink.setStrokeWidth(1.75f);
        ink.setStrokeJoin(Paint.Join.ROUND);
        ink.setStrokeCap(Paint.Cap.ROUND);
        ink.setStyle(Paint.Style.STROKE);
        switch (icon) {
            case 0 -> {
                outline.moveTo(3,11);
                outline.lineTo(12,3.5f);
                outline.lineTo(21,11);
                outline.moveTo(5.5f,9);
                outline.lineTo(5.5f,20);
                outline.lineTo(10,20);
                outline.lineTo(10,14.5f);
                outline.lineTo(14,14.5f);
                outline.lineTo(14,20);
                outline.lineTo(18.5f,20);
                outline.lineTo(18.5f,9);
            }
            case 1 -> {
                for (int i=0;i<3;i++) {
                    int y=5+i*7, x=i==1 ? 15 : 8;
                    outline.moveTo(3,y);
                    outline.lineTo(x-2,y);
                    outline.moveTo(x+2,y);
                    outline.lineTo(21,y);
                    outline.addCircle(x,y,2,Path.Direction.CW);
                }
            }
            case 2 -> {
                outline.addCircle(12,12,8.75f,Path.Direction.CW);
                outline.addCircle(12,7.6f,.7f,Path.Direction.CW);
                outline.moveTo(12,11.4f);
                outline.lineTo(12,16.6f);
            }
            case NEXT -> {
                outline.moveTo(9,6);
                outline.lineTo(15,12);
                outline.lineTo(9,18);
            }
        }
    }

    @Override protected void onDraw(Canvas canvas) {
        canvas.save();
        canvas.scale(getWidth()/24f,getHeight()/24f);
        canvas.drawPath(outline,ink);
        canvas.restore();
    }
}
