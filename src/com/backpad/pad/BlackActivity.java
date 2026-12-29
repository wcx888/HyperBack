package com.backpad.pad;

import android.app.Activity;
import android.graphics.Color;
import android.os.Bundle;
import android.view.MotionEvent;
import android.view.View;
import android.view.WindowManager;

/**
 * 背屏纯黑常亮层。
 *
 * 目的：让背屏（displayId=1）保持在 ON 状态，使触摸 IC 继续上报，
 * 同时画面全黑——OLED 黑色像素不发光，肉眼几乎看不到，也不刺眼。
 *
 * 关键点：
 *  - FLAG_KEEP_SCREEN_ON 让这块屏不会自己熄掉
 *  - 吃掉所有触摸事件，避免事件再冒泡到下面的背屏 UI
 */
public class BlackActivity extends Activity {

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);

        WindowManager.LayoutParams lp = getWindow().getAttributes();
        lp.screenBrightness = 0.01f;   // 尽量把这块屏的亮度压到最低
        getWindow().setAttributes(lp);

        getWindow().addFlags(
                WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON
                        | WindowManager.LayoutParams.FLAG_SHOW_WHEN_LOCKED
                        | WindowManager.LayoutParams.FLAG_TURN_SCREEN_ON);

        View v = new View(this);
        v.setBackgroundColor(Color.BLACK);
        v.setOnTouchListener(new View.OnTouchListener() {
            @Override
            public boolean onTouch(View view, MotionEvent event) {
                return true;   // 消费掉，不再往下传
            }
        });
        setContentView(v);

        getWindow().getDecorView().setSystemUiVisibility(
                View.SYSTEM_UI_FLAG_FULLSCREEN
                        | View.SYSTEM_UI_FLAG_HIDE_NAVIGATION
                        | View.SYSTEM_UI_FLAG_IMMERSIVE_STICKY
                        | View.SYSTEM_UI_FLAG_LAYOUT_FULLSCREEN
                        | View.SYSTEM_UI_FLAG_LAYOUT_HIDE_NAVIGATION
                        | View.SYSTEM_UI_FLAG_LAYOUT_STABLE);

        System.out.println("[black] onCreate display=" + getDisplay().getDisplayId()
                + " " + getDisplay().getMode().getPhysicalWidth()
                + "x" + getDisplay().getMode().getPhysicalHeight());
    }

    @Override
    public void onWindowFocusChanged(boolean hasFocus) {
        super.onWindowFocusChanged(hasFocus);
        System.out.println("[black] focus=" + hasFocus);
    }
}
