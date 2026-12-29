package com.backpad.pad;

import android.app.Activity;
import android.content.Intent;
import android.view.Gravity;
import android.widget.*;
import android.graphics.*;
import android.graphics.drawable.RippleDrawable;
import android.content.res.ColorStateList;

/** Compact settings row. The label opens setup, the switch only toggles the session. */
public final class MappingControls extends LinearLayout {
    private final MappingEngine engine;
    private final TextView state;
    private final MappingSwitch toggle;
    private final Runnable observer = this::update;
    private final boolean outside;
    private int dp(int n) { return Math.round(n * getResources().getDisplayMetrics().density); }

    public static void add(Activity screen, LinearLayout card) {
        card.addView(new MappingControls(screen,true));
    }

    MappingControls(Activity screen, boolean outside) {
        super(screen);
        this.outside = outside;
        engine = new MappingEngine(screen);
        setGravity(Gravity.CENTER_VERTICAL);
        setMinimumHeight(dp(66));
        LinearLayout copy = new LinearLayout(screen);
        copy.setOrientation(VERTICAL);
        copy.setPadding(dp(16),dp(11),dp(6),dp(11));
        TextView name = new TextView(screen);
        name.setTextSize(16);
        name.setTextColor(0xff17171a);
        name.setText(outside ? "背屏触控映射" : "启用映射");
        copy.addView(name);
        state = new TextView(screen);
        state.setTextSize(14);
        state.setPadding(0,dp(3),0,0);
        copy.addView(state);
        addView(copy,new LayoutParams(0,-2,1));
        toggle = new MappingSwitch(screen);
        toggle.setMinHeight(dp(48));
        toggle.setMinWidth(dp(64));
        toggle.setContentDescription("启用背屏映射");

        toggle.setOnClickListener(v -> {
            toggle.setChecked(MappingEngine.running);
            if (!engine.pending() && engine.activeTarget()==null) {
                if (outside) screen.startActivity(new Intent(screen,MainActivity.class));
                else ((MainActivity)screen).openFolder();
                Toast.makeText(screen,"请先选择主屏目标区域",0).show();
            } else engine.toggle();
        });
        addView(toggle);
        setPadding(0,0,dp(12),0);
        if (outside) {
            TextView arrow = new TextView(screen);
            arrow.setText("›");
            arrow.setTextSize(24);
            arrow.setTextColor(0xff999ca4);
            arrow.setGravity(Gravity.CENTER);
            addView(arrow,new LayoutParams(dp(28),dp(48)));
            setBackground(new RippleDrawable(ColorStateList.valueOf(0x10000000),null,null));
            setOnClickListener(v -> screen.startActivity(new Intent(screen,MainActivity.class)));
        }
    }
    // Match the geometry of the main settings toggle without requiring a Compose host.
    static final class MappingSwitch extends CompoundButton {
        private final Paint ink = new Paint(Paint.ANTI_ALIAS_FLAG);
        private float progress;
        private android.animation.ValueAnimator animation;
        MappingSwitch(Activity context) {
            super(context);
            setButtonDrawable(null);
            setBackground(null);
            setClickable(true);
            setFocusable(true);
        }
        @Override public CharSequence getAccessibilityClassName() { return Switch.class.getName(); }
        @Override public void setChecked(boolean checked) {
            super.setChecked(checked);
            float target=checked ? 1f : 0f;
            if (animation!=null) animation.cancel();
            if (!isLaidOut() || !android.animation.ValueAnimator.areAnimatorsEnabled()) {
                progress=target;
                invalidate();
            } else if (progress!=target) {
                animation=android.animation.ValueAnimator.ofFloat(progress,target);
                animation.setDuration(160);
                animation.addUpdateListener(a -> { progress=(float)a.getAnimatedValue(); invalidate(); });
                animation.start();
            }
        }
        @Override protected void onDraw(Canvas canvas) {
            float d=getResources().getDisplayMetrics().density;
            float left=(getWidth()-64*d)/2, top=(getHeight()-28*d)/2;
            ink.setColor(Color.rgb(228-Math.round(176*progress),228-Math.round(29*progress),230-Math.round(141*progress)));
            canvas.drawRoundRect(left,top,left+64*d,top+28*d,14*d,14*d,ink);
            float x=left+(2+20*progress)*d;
            ink.setColor(isPressed()?0xfff2f3f4:Color.WHITE);
            canvas.drawRoundRect(x,top+2*d,x+40*d,top+26*d,12*d,12*d,ink);
        }
    }
    private void update() {
        toggle.setEnabled(!MappingEngine.busy && !MappingEngine.checking);
        toggle.setChecked(MappingEngine.running);
        state.setTextColor(MappingEngine.running ? 0xff1765da : 0xff696970);
        state.setText(MappingEngine.busy ? "正在切换映射…" : MappingEngine.checking ? "正在检查映射…"
                : MappingEngine.running ? "运行中 · "+engine.session()
                : engine.pending() ? "恢复未确认，点开关重试"
                : !MappingEngine.error.isEmpty() ? MappingEngine.error
                : engine.activeTarget()==null ? "未设置目标 · 点按配置" : outside ? engine.selectionLabel() : "已关闭 · 需要 Root 权限");
    }
    @Override protected void onAttachedToWindow() {
        super.onAttachedToWindow();
        MappingEngine.listen(observer);
    }
    @Override protected void onDetachedFromWindow() {
        MappingEngine.forget(observer);
        super.onDetachedFromWindow();
    }
    @Override public void onWindowFocusChanged(boolean focus) {
        super.onWindowFocusChanged(focus);
        if (focus && outside) engine.check();
    }
}
