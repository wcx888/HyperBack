package dev.hyperback.gestures;

import android.content.*;
import android.graphics.drawable.Icon;
import android.database.ContentObserver;
import android.provider.Settings;
import android.os.Handler;
import android.os.Looper;
import android.service.quicksettings.Tile;
import android.service.quicksettings.TileService;
import android.widget.Toast;

public abstract class ChargingTile extends TileService {
    private final Handler main = new Handler(Looper.getMainLooper());
    private int generation;
    private boolean changing, listening;
    private final ContentObserver observer = new ContentObserver(main) {
        @Override public void onChange(boolean selfChange) {
            if (listening && !changing) request(false);
        }
    };
    abstract String label(int state);
    abstract int icon(boolean active);

    @Override public void onStartListening() {
        super.onStartListening();
        if (!listening) {
            listening=true;
            getContentResolver().registerContentObserver(Settings.Secure.getUriFor(ChargingSwitch.WIRED_FLAG),false,observer);
            getContentResolver().registerContentObserver(Settings.Secure.getUriFor(ChargingSwitch.PROTECT_MODE),false,observer);
        }
        if (!changing) request(false);
    }

    @Override public void onStopListening() {
        if (listening) getContentResolver().unregisterContentObserver(observer);
        listening=false;
        super.onStopListening();
    }

    @Override public void onClick() {
        super.onClick();
        Runnable toggle = () -> { if (!changing) request(true); };
        if (isLocked()) unlockAndRun(toggle); else toggle.run();
    }

    private void request(boolean toggle) {
        int id = ++generation;
        changing = toggle;
        var intent = new Intent(ChargingSwitch.ACTION).setPackage("android")
                .addFlags(Intent.FLAG_RECEIVER_FOREGROUND).putExtra("toggle",toggle);
        sendOrderedBroadcast(intent,null,new BroadcastReceiver() {
            @Override public void onReceive(Context context,Intent reply) {
                if (id!=generation) return;
                changing = false;
                int state = getResultCode();
                show(state);
                if (toggle && state==ChargingSwitch.UNAVAILABLE) {
                    Toast.makeText(context,getResultData()==null ? "充电开关未加载，请检查系统框架作用域并重启" : getResultData(),Toast.LENGTH_SHORT).show();
                }
            }
        },main,ChargingSwitch.UNAVAILABLE,null,null);
    }

    private void show(int state) {
        Tile tile=getQsTile();
        if (tile==null) return;
        boolean on=state==ChargingSwitch.ON;
        String status=state==ChargingSwitch.UNAVAILABLE ? "暂不可用" : label(state);
        tile.setState(on ? Tile.STATE_ACTIVE : Tile.STATE_INACTIVE);
        tile.setSubtitle(status);
        tile.setStateDescription(status);
        tile.setIcon(Icon.createWithResource(this,icon(on)));
        tile.updateTile();
    }

    public static final class Protect extends ChargingTile {
        @Override String label(int state) {
            return state==ChargingSwitch.ON ? "充至 80% · 标准充电" : state==ChargingSwitch.OTHER ? "自定义 · 点击开启保护" : "正常充满 · 极速充电";
        }
        @Override int icon(boolean on) { return on ? R.drawable.battery_protect : R.drawable.battery_full; }
    }
}
