package dev.hyperback.gestures;

import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.Intent;
import android.os.Handler;
import android.os.Looper;
import android.service.quicksettings.Tile;
import android.service.quicksettings.TileService;
import android.widget.Toast;

public final class ScreenHoldTile extends TileService {
    private final Handler main = new Handler(Looper.getMainLooper());
    private int requestId;
    private boolean changing;

    @Override public void onStartListening() {
        super.onStartListening();
        if (!changing) request(false);
    }

    @Override public void onClick() {
        super.onClick();
        Runnable toggle = () -> { if (!changing) request(true); };
        if (isLocked()) unlockAndRun(toggle); else toggle.run();
    }

    private void request(boolean toggle) {
        int id = ++requestId;
        changing = toggle;
        Intent command = new Intent(ScreenHold.ACTION).setPackage("android")
                .addFlags(Intent.FLAG_RECEIVER_FOREGROUND).putExtra("toggle", toggle);
        sendOrderedBroadcast(command, null, new BroadcastReceiver() {
            @Override public void onReceive(Context context, Intent reply) {
                if (id != requestId) return;
                changing = false;
                int state = getResultCode();
                Tile tile = getQsTile();
                if (tile != null) {
                    boolean on = state == ScreenHold.ON;
                    String description = on ? "电源键熄屏 · 应用继续运行" : state == ScreenHold.OFF ? "电源键行为由系统控制" : android.os.Build.VERSION.SDK_INT < 34 ? "需要 Android 14+" : "系统框架未响应";
                    tile.setState(on ? Tile.STATE_ACTIVE : Tile.STATE_INACTIVE);
                    tile.setIcon(android.graphics.drawable.Icon.createWithResource(context,
                            on ? R.drawable.screen_hold_enabled : R.drawable.screen_hold));
                    tile.setSubtitle(description);
                    tile.setStateDescription(description);
                    tile.updateTile();
                }
                if (toggle && state == ScreenHold.UNAVAILABLE)
                    Toast.makeText(context, "装睡模式未确认，请检查系统框架作用域和解锁状态", Toast.LENGTH_SHORT).show();
            }
        }, main, ScreenHold.UNAVAILABLE, null, null);
    }
}

