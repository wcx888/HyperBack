package dev.hyperback.gestures;

import android.content.*;
import android.database.ContentObserver;
import android.os.Handler;
import android.os.Looper;
import android.provider.Settings;
import android.service.quicksettings.Tile;
import android.service.quicksettings.TileService;
import android.widget.Toast;

public final class DeveloperTile extends TileService {
    private final Handler main = new Handler(Looper.getMainLooper());
    private boolean listening;
    private boolean changing;
    private int sequence;
    private final ContentObserver observer = new ContentObserver(main) {
        @Override public void onChange(boolean selfChange) { if (listening && !changing) showState(); }
    };
    @Override public void onStartListening() {
        super.onStartListening();
        if (!listening) {
            getContentResolver().registerContentObserver(Settings.Global.getUriFor(DeveloperSwitch.SETTING),false,observer);
            getContentResolver().registerContentObserver(Settings.Global.getUriFor(DeveloperSwitch.USB_DEBUGGING),false,observer);
        }
        listening = true;
        showState();
    }
    @Override public void onStopListening() {
        if (listening) getContentResolver().unregisterContentObserver(observer);
        listening = false;
        super.onStopListening();
    }
    @Override public void onClick() {
        super.onClick();
        Runnable toggle = () -> { if (!changing) requestToggle(); };
        if (isLocked()) unlockAndRun(toggle); else toggle.run();
    }
    private void showState() {
        Tile tile = getQsTile();
        if (tile == null) return;
        tile.setLabel(getString(R.string.super_developer_tile));
        boolean developer = Settings.Global.getInt(getContentResolver(),DeveloperSwitch.SETTING,0) != 0;
        boolean usb = Settings.Global.getInt(getContentResolver(),DeveloperSwitch.USB_DEBUGGING,0) != 0;
        boolean active = developer && usb;
        tile.setState(active ? Tile.STATE_ACTIVE : Tile.STATE_INACTIVE);
        tile.setIcon(android.graphics.drawable.Icon.createWithResource(this,active ? R.drawable.dev_tile_enabled : R.drawable.dev_tile));
        tile.setSubtitle(active ? "开发者选项与 USB 调试开启" : developer || usb ? "部分开启" : "开发者选项与 USB 调试关闭");
        tile.updateTile();
    }
    private void requestToggle() {
        changing = true;
        int id = ++sequence;
        Intent msg = new Intent(DeveloperSwitch.ACTION).setPackage("android").addFlags(Intent.FLAG_RECEIVER_FOREGROUND).putExtra("toggle",true);
        sendOrderedBroadcast(msg,null,new BroadcastReceiver() {
            @Override public void onReceive(Context c,Intent intent) {
                changing = false;
                if (id != sequence) return;
                int state = getResultCode();
                showState();
                if (state == DeveloperSwitch.UNAVAILABLE)
                    Toast.makeText(c,"无法切换，请检查系统框架作用域和设备管理限制",Toast.LENGTH_SHORT).show();
                else if (state == 1)
                    Toast.makeText(c,"USB 安装和 USB 调试（安全设置）请长按磁贴，在系统页面确认",Toast.LENGTH_LONG).show();
            }
        },main,DeveloperSwitch.UNAVAILABLE,null,null);
    }
}
