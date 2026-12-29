package com.backpad.pad;

import android.app.Application;
import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.Intent;
import android.content.IntentFilter;
import android.hardware.display.DisplayManager;
import android.os.Bundle;
import android.os.ResultReceiver;
import android.view.Display;

public final class BackPadHook {
    static final String TARGET = "com.xiaomi.subscreencenter";
    static final String CHECK = "dev.hyperback.gestures.pad.CHECK_REAR_HOOK";
    static final String PERMISSION = "dev.hyperback.gestures.pad.permission.CHECK_REAR_HOOK";

    public static void register(Application app) {
        app.registerReceiver(new BroadcastReceiver() {
            @Override public void onReceive(Context context, Intent request) {
                ResultReceiver receiver = request.getParcelableExtra("reply");
                if (receiver == null) return;
                Display display = app.getSystemService(DisplayManager.class).getDisplay(1);
                Bundle status = new Bundle();
                status.putString("message", display == null ? "Hook 已连接，系统尚未提供背屏"
                    : display.getState() == Display.STATE_ON ? "Hook 已连接，背屏已亮"
                    : "Hook 已连接，背屏当前未亮");
                receiver.send(0, status);
            }
        }, new IntentFilter(CHECK), PERMISSION, null, Context.RECEIVER_EXPORTED);
        android.util.Log.i("HyperBack","BackPad: rear diagnostic receiver ready");
    }
}
