package com.backpad.pad;

import android.app.Service;
import android.content.Context;
import android.content.Intent;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.Paint;
import android.graphics.PixelFormat;
import android.widget.Button;
import android.widget.FrameLayout;
import android.widget.LinearLayout;
import android.widget.TextView;
import android.widget.Toast;
import android.graphics.drawable.GradientDrawable;
import android.graphics.Typeface;
import android.os.IBinder;
import android.view.Gravity;
import android.view.MotionEvent;
import android.view.View;
import android.view.WindowManager;

/**
 * 悬浮框选（两段式）：
 *   1) 先出现一个小球，可随意拖动，不挡操作 —— 你可以先去打开游戏
 *   2) 进游戏后点小球，展开全屏框选，拖到目标位置后点「确定」
 * 保存的是真实屏幕像素，注入直接用，无旋转换算。
 */
public class OverlayPicker extends Service {

    private WindowManager wm;
    private BallView ball;
    private FrameView frame;
    private WindowManager.LayoutParams ballLp, frameLp;

    @Override public IBinder onBind(Intent i) { return null; }

    @Override public int onStartCommand(Intent intent, int flags, int startId) {
        if (ball != null || frame != null) return START_NOT_STICKY;
        wm = (WindowManager) getSystemService(Context.WINDOW_SERVICE);
        showBall();
        return START_NOT_STICKY;
    }

    private void showBall() {
        ball = new BallView(this);
        int size = dp(52);
        ballLp = new WindowManager.LayoutParams(size, size,
                WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY,
                WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE
                        | WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN,
                PixelFormat.TRANSLUCENT);
        ballLp.gravity = Gravity.TOP | Gravity.START;
        ballLp.x = dp(16);
        ballLp.y = dp(96);
        try {
            wm.addView(ball, ballLp);
        } catch (RuntimeException error) {
            Toast.makeText(this, "无法显示框选球，请检查悬浮窗权限", Toast.LENGTH_LONG).show();
            stopSelf();
        }
    }

    private void expand() {
        if (frame != null) return;
        frame = new FrameView(this);
        frameLp = new WindowManager.LayoutParams(
                WindowManager.LayoutParams.MATCH_PARENT,
                WindowManager.LayoutParams.MATCH_PARENT,
                WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY,
                WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE
                        | WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN
                        | WindowManager.LayoutParams.FLAG_LAYOUT_NO_LIMITS,
                PixelFormat.TRANSLUCENT);
        frameLp.gravity = Gravity.TOP | Gravity.START;
        frameLp.setFitInsetsTypes(0);
        frameLp.x = 0; frameLp.y = 0;
        try {
            frameLp.layoutInDisplayCutoutMode =
                    WindowManager.LayoutParams.LAYOUT_IN_DISPLAY_CUTOUT_MODE_ALWAYS;
        } catch (Throwable ignored) { }
        try {
            frameLp.screenOrientation =
                    Prefs.landscape(this) ? android.content.pm.ActivityInfo.SCREEN_ORIENTATION_LANDSCAPE : android.content.pm.ActivityInfo.SCREEN_ORIENTATION_PORTRAIT;
        } catch (Throwable ignored) { }
        try {
            wm.addView(frame, frameLp);
            if (ball != null) { wm.removeView(ball); ball = null; }
        } catch (RuntimeException error) {
            frame = null;
            Toast.makeText(this, "无法打开框选，请重新授权悬浮窗", Toast.LENGTH_LONG).show();
            stopSelf();
        }
    }

    private int dp(int value) {
        return Math.round(value * getResources().getDisplayMetrics().density);
    }

    private void done(boolean save, boolean copy) {
        if (save && frame != null) {
            if ((frame.stick != null) != Stick.enabled(this) || frame.landscape != Prefs.landscape(this)
                    || !frame.profile.equals(Prefs.profileId(this))) {
                Toast.makeText(this, "配置已切换，请重新框选", Toast.LENGTH_SHORT).show();
                stopSelf();
                return;
            }
            if ((frame.getWidth() > frame.getHeight()) != frame.landscape) {
                Toast.makeText(this, frame.landscape ? "请在横屏游戏中框选" : "请切回竖屏后框选", Toast.LENGTH_SHORT).show();
                return;
            }
            if (frame.stick == null) {
                float[] r = frame.pixels();
                if (r[2]-r[0]<20 || r[3]-r[1]<20) {Toast.makeText(this,"宽高至少 20 px",0).show(); return;}
                if (copy) {
                    java.util.List<Profiles.P> profiles = Profiles.all(this);
                    String name = "配置 " + (profiles.size() + 1);
                    profiles.add(new Profiles.P(name, "", 0, 0, 0, 0));
                    Profiles.saveAll(this, profiles);
                    getSharedPreferences(Prefs.NAME,0).edit().putBoolean("orientation_"+profiles.get(profiles.size()-1).id,frame.landscape).apply();
                    Profiles.setActive(this, profiles.size() - 1);
                    Toast.makeText(this, "已另存为「" + name + "」", Toast.LENGTH_SHORT).show();
                }
                Prefs.saveDstPx(this, r[0], r[1], r[2], r[3]);
                Profiles.updateActiveRect(this, r);
                getSharedPreferences(Prefs.NAME, 0).edit()
                        .putFloat(Prefs.targetRatioKey(this), frame.picker.getFixedRatio()).apply();
            } else {
                frame.stick.value().save(this);
                Toast.makeText(this, "已保存摇杆，请返回配置应用映射", Toast.LENGTH_SHORT).show();
            }
        }
        stopSelf();
        Intent i = new Intent(this, MainActivity.class);
        i.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
        i.addFlags(Intent.FLAG_ACTIVITY_SINGLE_TOP | Intent.FLAG_ACTIVITY_CLEAR_TOP);
        startActivity(i);
    }

    @Override public void onDestroy() {
        try { if (frame != null) wm.removeView(frame); } catch (Throwable ignored) { }
        try { if (ball != null) wm.removeView(ball); } catch (Throwable ignored) { }
        frame = null; ball = null;
        super.onDestroy();
    }

    /** 悬浮小球 */
    class BallView extends View {
        final Paint p = new Paint(), t = new Paint();
        float downX, downY;
        int ox, oy;
        boolean moved;

        BallView(Context c) {
            super(c);
            p.setColor(0xff1765da);
            p.setAntiAlias(true);
            t.setColor(Color.WHITE);
            t.setTextSize(dp(17));
            t.setTypeface(Typeface.DEFAULT_BOLD);
            t.setTextAlign(Paint.Align.CENTER);
        }

        @Override protected void onDraw(Canvas c) {
            c.drawCircle(getWidth() / 2f, getHeight() / 2f, getWidth() / 2f - 6, p);
            c.drawText("框", getWidth() / 2f, getHeight() / 2f + dp(6), t);
        }

        @Override public boolean onTouchEvent(MotionEvent e) {
            switch (e.getAction()) {
                case MotionEvent.ACTION_DOWN:
                    downX = e.getRawX(); downY = e.getRawY();
                    ox = ballLp.x; oy = ballLp.y; moved = false;
                    return true;
                case MotionEvent.ACTION_MOVE:
                    if (Math.abs(e.getRawX() - downX) > 12 || Math.abs(e.getRawY() - downY) > 12) moved = true;
                    ballLp.x = (int) (ox + e.getRawX() - downX);
                    ballLp.y = (int) (oy + e.getRawY() - downY);
                    try { wm.updateViewLayout(this, ballLp); } catch (Throwable ignored) { }
                    return true;
                case MotionEvent.ACTION_UP:
                    if (!moved) expand();
                    return true;
            }
            return super.onTouchEvent(e);
        }
    }

    /** All edits stay in the overlay until the user confirms. */
    class FrameView extends FrameLayout {
        final boolean landscape;
        final String profile;
        final int widthPx, heightPx;
        final RectPickerView picker;
        final StickPicker stick;
        final LinearLayout tools;
        final TextView info;
        final Button[] ratios = new Button[4];
        final float[] values = {0, 1, 4f / 3f, 16f / 9f};

        FrameView(Context context) {
            super(context);
            landscape = Prefs.landscape(context);
            profile = Prefs.profileId(context);
            widthPx = landscape ? 2608 : 1200;
            heightPx = landscape ? 1200 : 2608;
            if (Stick.enabled(context)) {
                picker = null;
                stick = new StickPicker(context, landscape, this::refresh);
                addView(stick, new LayoutParams(-1, -1));
            } else {
                stick = null;
                picker = new RectPickerView(context);
                picker.setKind(RectPickerView.KIND_MAIN);
                picker.setMainLandscape(landscape);
                picker.setOverlayMode();
                float[] saved = Prefs.loadDstPx(context);
                if (saved == null) saved = landscape ? Profiles.minimap() : new float[]{300, 1004, 900, 1604};
                picker.l = saved[0] / widthPx;
                picker.t = saved[1] / heightPx;
                picker.r = saved[2] / widthPx;
                picker.b = saved[3] / heightPx;
                picker.restoreAspectMode(getSharedPreferences(Prefs.NAME, 0)
                        .getFloat(Prefs.targetRatioKey(context), 0f));
                addView(picker, new LayoutParams(-1, -1));
            }

            tools = new LinearLayout(context);
            tools.setOrientation(LinearLayout.VERTICAL);
            tools.setPadding(dp(8), dp(6), dp(8), dp(8));
            android.graphics.drawable.GradientDrawable panel = new android.graphics.drawable.GradientDrawable();
            panel.setCornerRadius(dp(20));
            panel.setColor(0xfcffffff);
            tools.setBackground(panel);
            tools.setElevation(dp(5));
            LayoutParams lp = new LayoutParams(-2, -2, Gravity.BOTTOM | Gravity.CENTER_HORIZONTAL);
            lp.setMargins(dp(8), dp(8), dp(8), dp(8));
            addView(tools, lp);
            setOnApplyWindowInsetsListener((v, insets) -> {
                android.graphics.Insets safe = insets.getInsets(android.view.WindowInsets.Type.systemBars()
                        | android.view.WindowInsets.Type.displayCutout()
                        | android.view.WindowInsets.Type.mandatorySystemGestures());
                lp.setMargins(dp(8) + safe.left, dp(8) + safe.top, dp(8) + safe.right, dp(8) + safe.bottom);
                tools.setLayoutParams(lp);
                return insets;
            });

            LinearLayout heading = row();
            info = new TextView(context);
            info.setTextColor(0xff17171a);
            info.setTextSize(13);
            info.setGravity(Gravity.CENTER);
            heading.addView(info, new LinearLayout.LayoutParams(0, -1, 3));
            control(heading, "换边", v -> {
                lp.gravity = Gravity.CENTER_HORIZONTAL
                        | ((lp.gravity & Gravity.VERTICAL_GRAVITY_MASK) == Gravity.BOTTOM ? Gravity.TOP : Gravity.BOTTOM);
                tools.setLayoutParams(lp);
            });
            LinearLayout locks = row();
            if (stick != null) {
                for (int delta : new int[]{-10, -1, 1, 10})
                    control(locks, (delta > 0 ? "+" : "") + delta, v -> stick.grow(delta))
                            .setContentDescription("半径调整 " + delta + " 像素");
            } else {
                String[] names = {"自由", "1:1", "4:3", "16:9"};
                for (int i = 0; i < names.length; i++) {
                    float ratio = values[i];
                    ratios[i] = control(locks, names[i], v -> picker.setAspectPreset(ratio));
                }
            }
            LinearLayout move = row();
            control(move, "←", v -> nudge(-1, 0)).setContentDescription("左移一像素");
            control(move, "↑", v -> nudge(0, -1)).setContentDescription("上移一像素");
            control(move, "↓", v -> nudge(0, 1)).setContentDescription("下移一像素");
            control(move, "→", v -> nudge(1, 0)).setContentDescription("右移一像素");
            LinearLayout actions = row();
            control(actions, "取消", v -> done(false, false));
            if (stick == null) {
                control(actions, "另存", v -> done(true, true));
                control(actions, "全屏", v -> {
                    picker.setAspectPreset(0f);
                    picker.setRectPct(50, 50, 100, 100);
                });
            } else {
                control(actions, "撤销调整", v -> {
                    Stick original = Stick.load(OverlayPicker.this);
                    stick.reset(original);
                });
            }
            select(control(actions, "确定", v -> done(true, false)), true);
            if (picker != null) picker.setOnRegionChanged(this::refresh);
            refresh();
        }

        private LinearLayout row() {
            LinearLayout row = new LinearLayout(getContext());
            tools.addView(row, new LinearLayout.LayoutParams(-1, dp(44)));
            return row;
        }

        @Override protected void onMeasure(int widthSpec, int heightSpec) {
            LayoutParams lp = (LayoutParams) tools.getLayoutParams();
            lp.width = Math.max(1, Math.min(dp(344), MeasureSpec.getSize(widthSpec) - lp.leftMargin - lp.rightMargin));
            super.onMeasure(widthSpec, heightSpec);
        }

        private Button control(LinearLayout row, String text, OnClickListener action) {
            Button button = new Button(getContext());
            button.setText(text);
            button.setTextSize(14);
            button.setMinWidth(0);
            button.setMinHeight(0);
            button.setPadding(0, 0, 0, 0);
            button.setOnClickListener(action);
            select(button, false);
            LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(0, -1, 1);
            lp.setMargins(dp(2), dp(2), dp(2), dp(2));
            row.addView(button, lp);
            return button;
        }

        private void select(Button button, boolean selected) {
            GradientDrawable bg = new GradientDrawable();
            bg.setCornerRadius(dp(12));
            bg.setColor(selected ? 0xff1765da : 0xffedf1f7);
            button.setBackgroundTintList(null);
            button.setBackground(new android.graphics.drawable.RippleDrawable(
                    android.content.res.ColorStateList.valueOf(0x42ffffff), bg, null));
            button.setSelected(selected);
            button.setTextColor(selected ? Color.WHITE : 0xff17171a);
        }

        float[] pixels() {
            return new float[]{Math.round(picker.l * widthPx), Math.round(picker.t * heightPx),
                    Math.round(picker.r * widthPx), Math.round(picker.b * heightPx)};
        }

        private void refresh() {
            if (stick != null) {
                Stick s = stick.value();
                info.setText("圆心 " + s.x + ", " + s.y + "   ·   半径 " + s.radius);
                return;
            }
            float[] r = pixels();
            info.setText((int)r[0] + ", " + (int)r[1] + "   ·   "
                    + (int)(r[2] - r[0]) + " × " + (int)(r[3] - r[1]));
            for (int i = 0; i < ratios.length; i++) {
                boolean active = picker.getFixedRatio() == values[i];
                if (ratios[i].isSelected() != active) select(ratios[i], active);
            }
        }

        private void nudge(int x, int y) {
            if (stick != null) { stick.nudge(x, y); return; }
            float dx = Math.max(-picker.l, Math.min(1f - picker.r, (float)x / widthPx));
            float dy = Math.max(-picker.t, Math.min(1f - picker.b, (float)y / heightPx));
            picker.l += dx; picker.r += dx;
            picker.t += dy; picker.b += dy;
            picker.invalidate();
            refresh();
        }
    }
}
