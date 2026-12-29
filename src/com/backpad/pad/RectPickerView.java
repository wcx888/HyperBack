package com.backpad.pad;

import android.content.Context;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.Paint;
import android.graphics.RectF;
import android.view.MotionEvent;
import android.view.View;

/**
 * 设备示意 + 矩形框选（v2）。
 *
 * 交互：
 *  - 四个角有圆形手柄，拖手柄 = 缩放
 *  - 框内任意位置拖动 = 整体移动
 *  - 框外拖动 = 重新画一个框（松手时如果太小，自动回退到上一次的框，不会留小点）
 *  - 长按框外不动作
 */
public class RectPickerView extends View {

    public static final int KIND_BACK = 0;
    public static final int KIND_MAIN = 1;

    private final Paint pBody = new Paint();
    private final Paint pScreen = new Paint();
    private final Paint pGrid = new Paint();
    private final Paint pBorder = new Paint();
    private final Paint pFill = new Paint();
    private final Paint pHandle = new Paint();
    private final Paint pHandleRing = new Paint();
    private final Paint pCam = new Paint();
    private final Paint pCamRing = new Paint();
    private final Paint pText = new Paint();
    private final Paint pDim = new Paint();

    /** 归一化矩形（相对屏幕区域） */
    public float l = 0f, t = 0f, r = 0.45f, b = 0.55f;

    private int kind = KIND_BACK;
    private boolean camRight = false;
    private boolean mainLandscape = false;
    private final float camFrac = RearTouchArea.cameraRatio();
    /** 网格吸附，1/16 */
    private boolean snap = true;
    /** false 时只显示不接收触摸（主页缩略图用），点击交给父容器 */
    private boolean interactive = true;
    /** true = 整屏即选区：不画机身示意，选区铺满整个 View */
    private boolean fullscreen = false;

    private static final int NONE = 0, MOVE = 1, NEW = 2,
            RESIZE_TL = 3, RESIZE_TR = 4, RESIZE_BL = 5, RESIZE_BR = 6;
    private int mode = NONE;
    private float grabOffX, grabOffY;
    private float savedL, savedT, savedR, savedB;
    private float downNx, downNy;
    private float fixedRatio;
    private Runnable onRegionChanged;

    void setOnRegionChanged(Runnable listener) { onRegionChanged = listener; }
    float getFixedRatio() { return fixedRatio; }

    private float selectionAspect() {
        if (kind == KIND_BACK) return RearTouchArea.aspect();
        return mainLandscape ? 2608f / 1200f : 1200f / 2608f;
    }

    void setOverlayMode() {
        setFullscreen(true);
        setSnap(false);
        setBackgroundColor(Color.TRANSPARENT);
        pScreen.setColor(Color.TRANSPARENT);
        pGrid.setColor(Color.TRANSPARENT);
        pDim.setColor(0x66000000);
        pFill.setColor(0x243478ff);
        pBorder.setStrokeWidth(getResources().getDisplayMetrics().density * 1.5f);
    }

    void restoreAspectMode(float ratio) {
        float height = b - t;
        if (ratio > 0 && height > 0
                && Math.abs((r - l) * selectionAspect() / height - ratio) < .002f) {
            fixedRatio = ratio;
        }
    }

    void setAspectPreset(float ratio) {
        fixedRatio = ratio;
        if (ratio <= 0) {
            regionChanged();
            return;
        }
        float normalized = ratio / selectionAspect();
        if (kind == KIND_MAIN) {
            float height = Math.min(Math.min(1f, 1f / normalized), Math.max(.06f, b - t));
            setRectPct((l + r) * 50f, (t + b) * 50f, height * normalized * 100f, height * 100f);
            return;
        }
        float width = 90f * Math.min(1f, normalized);
        float height = 90f * Math.min(1f, 1f / normalized);
        setRectPct((l + r) * 50f, (t + b) * 50f, width, height);
    }

    private void regionChanged() {
        invalidate();
        if (onRegionChanged != null) onRegionChanged.run();
    }

    private void resizeFixed(float x, float y) {
        boolean drawing = mode == NEW;
        float anchorX = drawing ? downNx : mode == RESIZE_TL || mode == RESIZE_BL ? savedR : savedL;
        float anchorY = drawing ? downNy : mode == RESIZE_TL || mode == RESIZE_TR ? savedB : savedT;
        boolean left = drawing ? x < anchorX : mode == RESIZE_TL || mode == RESIZE_BL;
        boolean top = drawing ? y < anchorY : mode == RESIZE_TL || mode == RESIZE_TR;
        float ratio = fixedRatio / selectionAspect();
        float maxWidth = Math.min(left ? anchorX : 1f - anchorX,
                (top ? anchorY : 1f - anchorY) * ratio);
        float dx = Math.max(0f, left ? anchorX - x : x - anchorX);
        float dy = Math.max(0f, top ? anchorY - y : y - anchorY);
        float width = Math.min(maxWidth, (dx + dy / ratio) / (1f + 1f / (ratio * ratio)));
        float height = width / ratio;
        l = left ? anchorX - width : anchorX;
        r = left ? anchorX : anchorX + width;
        t = top ? anchorY - height : anchorY;
        b = top ? anchorY : anchorY + height;
    }

    public RectPickerView(Context c) {
        super(c);
        pBody.setColor(0xffd6dee9);
        pScreen.setColor(0xfff1f5fb);
        pGrid.setColor(0xffdbe3ee);
        pGrid.setStrokeWidth(1f);
        pBorder.setColor(0xff1765da);
        pBorder.setStyle(Paint.Style.STROKE);
        pBorder.setStrokeWidth(3f);
        pFill.setColor(0x38287cff);
        pHandle.setColor(0xff1765da);
        pHandleRing.setColor(0xfff1f5fb);
        pHandleRing.setStyle(Paint.Style.STROKE);
        pHandleRing.setStrokeWidth(2f);
        pCam.setColor(0xFF2A3138);
        pCamRing.setColor(0xFF4A5662);
        pCamRing.setStyle(Paint.Style.STROKE);
        pCamRing.setStrokeWidth(5f);
        pText.setColor(0xff414959);
        pText.setTextSize(24f);
        pText.setAntiAlias(true);
        pDim.setColor(0x14294a80);
        setBackgroundColor(0x00000000);
    }

    /** 用百分比设置矩形：中心点 + 宽高 */
    public void setRectPct(float cxPct, float cyPct, float wPct, float hPct) {
        float w = Math.max(0.02f, Math.min(1f, wPct / 100f));
        float h = Math.max(0.02f, Math.min(1f, hPct / 100f));
        float cx = Math.max(0f, Math.min(1f, cxPct / 100f));
        float cy = Math.max(0f, Math.min(1f, cyPct / 100f));
        l = Math.max(0f, Math.min(1f - w, cx - w / 2f));
        t = Math.max(0f, Math.min(1f - h, cy - h / 2f));
        r = l + w;
        b = t + h;
        regionChanged();
    }

    /** 读取当前矩形的中心与宽高（百分比） */
    public float[] getRectPct() {
        return new float[]{(l + r) / 2f * 100f, (t + b) / 2f * 100f, (r - l) * 100f, (b - t) * 100f};
    }

    public void setKind(int k) { kind = k; requestLayout(); invalidate(); }
    public void setCamRight(boolean b) { camRight = b; invalidate(); }
    public void setMainLandscape(boolean b) { mainLandscape = b; requestLayout(); invalidate(); }
    public void setSnap(boolean b) { snap = b; }
    public void setInteractive(boolean b) { interactive = b; }
    public void setFullscreen(boolean b) { fullscreen = b; requestLayout(); invalidate(); }
    public float getCamFrac() { return camFrac; }
    public boolean isCamRight() { return camRight; }
    public boolean isMainLandscape() { return mainLandscape; }

    /** 整个背板（含摄像头块）的宽高比 */
    private float aspect() {
        if (kind == KIND_BACK) {
            return selectionAspect() * (1f + camFrac);
        }
        return mainLandscape ? 2608f / 1200f : 1200f / 2608f;
    }

    @Override
    protected void onMeasure(int wSpec, int hSpec) {
        if (fullscreen) {
            setMeasuredDimension(MeasureSpec.getSize(wSpec), MeasureSpec.getSize(hSpec));
            return;
        }
        int w = MeasureSpec.getSize(wSpec);
        int maxH = Math.round(getResources().getDisplayMetrics().heightPixels * 0.62f);
        int h = Math.round(w / aspect());
        if (h > maxH) {
            h = maxH;
            w = Math.round(h * aspect());
        }
        setMeasuredDimension(w, h);
    }

    /** 可框选的屏幕区域（像素） */
    private RectF screenRect() {
        if (fullscreen) return new RectF(0, 0, getWidth(), getHeight());
        if (kind == KIND_BACK) {
            float camW = getWidth() * (camFrac / (1f + camFrac));
            if (camRight) return new RectF(0, 0, getWidth() - camW, getHeight());
            return new RectF(camW, 0, getWidth(), getHeight());
        }
        return new RectF(0, 0, getWidth(), getHeight());
    }

    private RectF pxRect() {
        RectF s = screenRect();
        return new RectF(
                s.left + l * s.width(), s.top + t * s.height(),
                s.left + r * s.width(), s.top + b * s.height());
    }

    private float handleR() {
        float density = getResources().getDisplayMetrics().density;
        return Math.max(6f * density, Math.min(10f * density,
                Math.min(getWidth(), getHeight()) * 0.03f));
    }

    @Override
    protected void onDraw(Canvas c) {
        RectF s = screenRect();

        if (fullscreen) {
            c.drawRect(0, 0, getWidth(), getHeight(), pScreen);
            for (int i = 1; i < 8; i++) {
                float gx = s.left + s.width() * i / 8f;
                float gy = s.top + s.height() * i / 8f;
                c.drawLine(gx, s.top, gx, s.bottom, pGrid);
                c.drawLine(s.left, gy, s.right, gy, pGrid);
            }
            RectF frc = pxRect();
            c.drawRect(0, 0, getWidth(), frc.top, pDim);
            c.drawRect(0, frc.bottom, getWidth(), getHeight(), pDim);
            c.drawRect(0, frc.top, frc.left, frc.bottom, pDim);
            c.drawRect(frc.right, frc.top, getWidth(), frc.bottom, pDim);
            c.drawRect(frc, pFill);
            c.drawRect(frc, pBorder);
            float fhr = handleR();
            float[][] fcs = {{frc.left, frc.top}, {frc.right, frc.top},
                             {frc.left, frc.bottom}, {frc.right, frc.bottom}};
            for (float[] pt : fcs) {
                c.drawCircle(pt[0], pt[1], fhr + 4f, pHandleRing);
                c.drawCircle(pt[0], pt[1], fhr, pHandle);
            }

            return;
        }

        if (kind == KIND_BACK) {
            float camW = getWidth() * (camFrac / (1f + camFrac));
            RectF cam = camRight
                    ? new RectF(getWidth() - camW, 0, getWidth(), getHeight())
                    : new RectF(0, 0, camW, getHeight());
            c.drawRoundRect(s, 12f, 12f, pScreen);
            c.drawRoundRect(cam, 12f, 12f, pBody);

            float cx = cam.centerX();
            float rad = Math.min(camW * 0.32f, getHeight() * 0.15f);
            c.drawCircle(cx, getHeight() * 0.30f, rad, pCam);
            c.drawCircle(cx, getHeight() * 0.30f, rad, pCamRing);
            c.drawCircle(cx, getHeight() * 0.70f, rad, pCam);
            c.drawCircle(cx, getHeight() * 0.70f, rad, pCamRing);
            if (camW > 90) {
                String s2 = "摄像头";
                c.drawText(s2, cx - pText.measureText(s2) / 2, getHeight() * 0.50f, pText);
            }
        } else {
            c.drawRoundRect(new RectF(0, 0, getWidth(), getHeight()), 30f, 30f, pBody);
            c.drawRoundRect(s, 20f, 20f, pScreen);
            float rad = Math.min(s.width(), s.height()) * 0.014f;
            if (mainLandscape) c.drawCircle(s.left + s.width() * 0.5f, s.top + rad * 2.6f, rad, pCam);
            else c.drawCircle(s.centerX(), s.top + rad * 2.6f, rad, pCam);
        }

        // 网格
        for (int i = 1; i < 8; i++) {
            float x = s.left + s.width() * i / 8f;
            float y = s.top + s.height() * i / 8f;
            c.drawLine(x, s.top, x, s.bottom, pGrid);
            c.drawLine(s.left, y, s.right, y, pGrid);
        }

        RectF rc = pxRect();
        // 框外压暗，突出选中区域（画四块）
        c.drawRect(0, 0, getWidth(), rc.top, pDim);
        c.drawRect(0, rc.bottom, getWidth(), getHeight(), pDim);
        c.drawRect(0, rc.top, rc.left, rc.bottom, pDim);
        c.drawRect(rc.right, rc.top, getWidth(), rc.bottom, pDim);

        c.drawRect(rc, pFill);
        c.drawRect(rc, pBorder);

        // 四角手柄
        float hr = handleR();
        float[][] corners = {{rc.left, rc.top}, {rc.right, rc.top}, {rc.left, rc.bottom}, {rc.right, rc.bottom}};
        for (float[] pt : corners) {
            c.drawCircle(pt[0], pt[1], hr + 4f, pHandleRing);
            c.drawCircle(pt[0], pt[1], hr, pHandle);
        }

        // 中心移动标记
        float ccx = rc.centerX(), ccy = rc.centerY();
        c.drawCircle(ccx, ccy, hr * 0.5f, pHandleRing);
        c.drawCircle(ccx, ccy, hr * 0.35f, pHandle);

    }

    private float snapVal(float v) {
        if (!snap) return v;
        // 精度 0.1%（原来是 1/16=6.25%，一拖就跳一大块）
        return Math.round(v * 1000f) / 1000f;
    }

    @Override
    public boolean onTouchEvent(MotionEvent e) {
        if (!interactive) return false;
        float x = e.getX(), y = e.getY();
        RectF s = screenRect();
        RectF rc = pxRect();
        float hr = 18 * getResources().getDisplayMetrics().density;

        switch (e.getActionMasked()) {
            case MotionEvent.ACTION_DOWN: {
                if (kind == KIND_BACK && !s.contains(x,y)) return false;
                getParent().requestDisallowInterceptTouchEvent(true);
                savedL = l; savedT = t; savedR = r; savedB = b;

                if (dist(x, y, rc.left, rc.top) < hr) { mode = RESIZE_TL; return true; }
                if (dist(x, y, rc.right, rc.top) < hr) { mode = RESIZE_TR; return true; }
                if (dist(x, y, rc.left, rc.bottom) < hr) { mode = RESIZE_BL; return true; }
                if (dist(x, y, rc.right, rc.bottom) < hr) { mode = RESIZE_BR; return true; }

                if (x > rc.left && x < rc.right && y > rc.top && y < rc.bottom) {
                    mode = MOVE;
                    grabOffX = x - rc.left;
                    grabOffY = y - rc.top;
                } else {
                    mode = NEW;
                    downNx = snapVal(clamp01((x - s.left) / s.width()));
                    downNy = snapVal(clamp01((y - s.top) / s.height()));
                    l = downNx; t = downNy;
                    r = downNx; b = downNy;
                }
                invalidate();
                return true;
            }
            case MotionEvent.ACTION_MOVE: {
                float nx = clamp01((x - s.left) / s.width());
                float ny = clamp01((y - s.top) / s.height());
                if (fixedRatio > 0 && mode != MOVE && mode != NONE) {
                    resizeFixed(nx, ny);
                    regionChanged();
                    return true;
                }
                switch (mode) {
                    case MOVE: {
                        float w = r - l, hh = b - t;
                        float nl = clamp01((x - grabOffX - s.left) / s.width());
                        float nt = clamp01((y - grabOffY - s.top) / s.height());
                        nl = Math.min(nl, 1 - w);
                        nt = Math.min(nt, 1 - hh);
                        l = nl; t = nt; r = nl + w; b = nt + hh;
                        break;
                    }
                    case NEW: {
                        float mx = snapVal(nx), my = snapVal(ny);
                        l = Math.min(mx, downNx);
                        t = Math.min(my, downNy);
                        r = Math.max(mx, downNx);
                        b = Math.max(my, downNy);
                        break;
                    }
                    case RESIZE_TL: l = Math.min(snapVal(nx), r - 0.05f); t = Math.min(snapVal(ny), b - 0.05f); break;
                    case RESIZE_TR: r = Math.max(snapVal(nx), l + 0.05f); t = Math.min(snapVal(ny), b - 0.05f); break;
                    case RESIZE_BL: l = Math.min(snapVal(nx), r - 0.05f); b = Math.max(snapVal(ny), t + 0.05f); break;
                    case RESIZE_BR: r = Math.max(snapVal(nx), l + 0.05f); b = Math.max(snapVal(ny), t + 0.05f); break;
                    default: break;
                }
                l = clamp01(l); t = clamp01(t); r = clamp01(r); b = clamp01(b);
                regionChanged();
                return true;
            }
            case MotionEvent.ACTION_UP:
            case MotionEvent.ACTION_CANCEL: {
                getParent().requestDisallowInterceptTouchEvent(false);
                if (e.getActionMasked() == MotionEvent.ACTION_CANCEL
                        || (fixedRatio > 0 && (r - l < .06f || b - t < .06f))) {
                    l = savedL; t = savedT; r = savedR; b = savedB;
                } else if (r - l < 0.06f || b - t < 0.06f) {
                    if (mode == NEW) { l = savedL; t = savedT; r = savedR; b = savedB; }
                    else {
                        if (r - l < 0.06f) r = Math.min(1f, l + 0.06f);
                        if (b - t < 0.06f) b = Math.min(1f, t + 0.06f);
                    }
                }
                mode = NONE;
                regionChanged();
                return true;
            }
            default:
                return super.onTouchEvent(e);
        }
    }

    private static float dist(float x1, float y1, float x2, float y2) {
        float dx = x1 - x2, dy = y1 - y2;
        return (float) Math.sqrt(dx * dx + dy * dy);
    }

    private static float clamp01(float v) {
        return v < 0 ? 0 : (v > 1 ? 1 : v);
    }
}
