package com.backpad.pad;

import android.content.Context;
import android.graphics.Canvas;
import android.graphics.Paint;
import android.view.MotionEvent;
import android.view.View;

/** Drag the centre to move, the rim to resize, or tap elsewhere to relocate. */
final class StickPicker extends View {
    private final Paint p = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final int width, height;
    private final float density;
    private Stick stick;
    private final Runnable changed;
    private int pointer = -1;
    private float offsetX, offsetY, radialOffset;
    private boolean sizing;

    StickPicker(Context c, boolean landscape, Runnable listener) {
        super(c);
        density = getResources().getDisplayMetrics().density;
        width = landscape ? 2608 : 1200;
        height = landscape ? 1200 : 2608;
        stick = Stick.load(c);
        changed = listener;
        setContentDescription("拖动圆心定位，拖动圆周调整半径");
    }

    void reset(Stick saved) { update(saved); }
    Stick value() { return stick; }

    void nudge(int dx, int dy) { move(stick.x + dx, stick.y + dy); }
    void grow(int delta) { resize(stick.radius + delta); }

    private void move(float x, float y) {
        int r = stick.radius;
        update(new Stick(Math.max(r, Math.min(width-1-r, Math.round(x))),
                Math.max(r, Math.min(height-1-r, Math.round(y))), r, stick.dead));
    }

    private void resize(float r) {
        int limit = Math.min(Math.min(stick.x, width-1-stick.x), Math.min(stick.y, height-1-stick.y));
        update(new Stick(stick.x, stick.y, Math.max(Stick.MIN, Math.min(limit, Math.round(r))), stick.dead));
    }

    private void update(Stick next) { stick = next; invalidate(); changed.run(); }

    @Override protected void onDraw(Canvas c) {
        float scale = getWidth() / (float)width;
        float x = stick.x * scale, y = stick.y * getHeight() / (float)height;
        float r = stick.radius * scale;
        p.setStyle(Paint.Style.FILL);
        p.setColor(0x383478ff);
        c.drawCircle(x, y, r, p);
        p.setStyle(Paint.Style.STROKE);
        p.setStrokeWidth(3 * density);
        p.setColor(0xb5122330);
        c.drawCircle(x, y, r, p);
        p.setStrokeWidth(1.5f * density);
        p.setColor(0xff478aff);
        c.drawCircle(x, y, r, p);
        float arm = Math.min(12 * density, r * .55f);
        c.drawLine(x-arm, y, x+arm, y, p);
        c.drawLine(x, y-arm, x, y+arm, p);
        p.setStyle(Paint.Style.FILL);
        for (int i=0; i<4; i++) {
            c.drawCircle(x+r, y, Math.min(5*density, r*.2f), p);
            c.rotate(90, x, y);
        }
    }

    @Override public boolean onTouchEvent(MotionEvent e) {
        int a = e.getActionMasked();
        if (a == MotionEvent.ACTION_DOWN) pointer = e.getPointerId(0);
        int i = e.findPointerIndex(pointer);
        if (a == MotionEvent.ACTION_CANCEL || i < 0) { pointer = -1; return true; }
        if (a == MotionEvent.ACTION_POINTER_DOWN || (a == MotionEvent.ACTION_POINTER_UP && i != e.getActionIndex())) return true;
        float x = e.getX(i)*width/getWidth(), y = e.getY(i)*height/getHeight();
        float dist = (float)Math.hypot(x-stick.x, y-stick.y);
        if (a == MotionEvent.ACTION_DOWN) {
            radialOffset = dist-stick.radius;
            sizing = Math.abs(radialOffset) < Math.min(stick.radius*.34f, 18*density*width/getWidth());
            offsetX = dist < stick.radius ? stick.x-x : 0;
            offsetY = dist < stick.radius ? stick.y-y : 0;
        }
        if (sizing) resize(dist-radialOffset);
        else move(x+offsetX,y+offsetY);
        if (a == MotionEvent.ACTION_UP || a == MotionEvent.ACTION_POINTER_UP) pointer = -1;
        return true;
    }
}

