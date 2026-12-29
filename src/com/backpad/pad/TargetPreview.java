package com.backpad.pad;

import android.content.Context;
import android.graphics.Canvas;
import android.graphics.Paint;
import android.graphics.RectF;
import android.view.View;

/** Displays the saved target within the selected orientation's full panel. */
final class TargetPreview extends View {
    private final Paint paint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final RectF screen = new RectF();
    private float[] region;
    private boolean stick, rear, right;
    void rear(Prefs.RearInput input) {
        rear=true;
        right=input.cameraRight;
        panelWidth=976;
        panelHeight=RearTouchArea.height();
        float[] r=input.edges;
        float offset=right?panelWidth-RearTouchArea.width():0;
        region=new float[]{r[0]*panelWidth-offset,r[1]*panelHeight,r[2]*panelWidth-offset,r[3]*panelHeight};
        invalidate();
    }
    private int panelWidth;
    private int panelHeight;

    TargetPreview(Context context) {
        super(context);
        setImportantForAccessibility(IMPORTANT_FOR_ACCESSIBILITY_NO);
    }

    void update(boolean landscape, float[] rectangle, boolean joystick) {
        stick = joystick;
        panelWidth = landscape ? 2608 : 1200;
        panelHeight = landscape ? 1200 : 2608;
        region = rectangle;
        invalidate();
    }

    @Override protected void onDraw(Canvas canvas) {
        if (panelWidth == 0 || panelHeight == 0) return;
        float margin = 8 * getResources().getDisplayMetrics().density;
        float scale = Math.min((getWidth() - 2 * margin) / panelWidth,
            (getHeight() - 2 * margin) / panelHeight);
        if (scale <= 0) return;
        float width = panelWidth * scale;
        float height = panelHeight * scale;
        float left = (getWidth() - width) / 2f;
        float top = (getHeight() - height) / 2f;
        screen.set(left, top, left + width, top + height);
        paint.setColor(0xffedf3fc);
        paint.setStyle(Paint.Style.FILL);
        canvas.drawRoundRect(screen, margin, margin, paint);
        paint.setColor(0xffb9c8db);
        paint.setStyle(Paint.Style.STROKE);
        paint.setStrokeWidth(getResources().getDisplayMetrics().density);
        canvas.drawRoundRect(screen, margin, margin, paint);
        if (rear && RearTouchArea.cameraRatio()>0) {
            paint.setStyle(Paint.Style.FILL);
            float strip=(panelWidth-RearTouchArea.width())*scale;
            float cx=right?screen.right-strip/2:screen.left+strip/2;
            canvas.drawCircle(cx,top+height*.29f,strip*.29f,paint);
            canvas.drawCircle(cx,top+height*.71f,strip*.29f,paint);
        }
        if (region != null) {
            canvas.save();
            android.graphics.Path outline=new android.graphics.Path();
            outline.addRoundRect(screen,margin,margin,android.graphics.Path.Direction.CW);
            canvas.clipPath(outline);
            float x1 = left + region[0] * scale;
            float y1 = top + region[1] * scale;
            float x2 = left + region[2] * scale;
            float y2 = top + region[3] * scale;
            paint.setStyle(Paint.Style.FILL);
            paint.setColor(0x55297fff);
            float x = (x1+x2)/2, y = (y1+y2)/2, radius = (x2-x1)/2;
            if (stick) canvas.drawCircle(x,y,radius,paint);
            else canvas.drawRect(x1, y1, x2, y2, paint);
            paint.setStyle(Paint.Style.STROKE);
            paint.setColor(0xff1765da);
            if (stick) {
                canvas.drawCircle(x,y,radius,paint);
                canvas.drawLine(x-radius/2,y,x+radius/2,y,paint);
                canvas.drawLine(x,y-radius/2,x,y+radius/2,paint);
            } else canvas.drawRect(x1, y1, x2, y2, paint);
            canvas.restore();
        }
    }
}
