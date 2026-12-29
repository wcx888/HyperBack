package com.backpad.pad;

import android.app.PendingIntent;
import android.content.Intent;
import android.service.quicksettings.Tile;
import android.service.quicksettings.TileService;
import dev.hyperback.gestures.R;

public final class MappingTile extends TileService {
    private MappingEngine engine;
    private final Runnable update = this::render;

    @Override public void onCreate() {
        super.onCreate();
        engine = new MappingEngine(this);
    }
    @Override public void onStartListening() {
        super.onStartListening();
        MappingEngine.listen(update);
        engine.check();
    }
    @Override public void onStopListening() {
        MappingEngine.forget(update);
        super.onStopListening();
    }
    @Override public void onDestroy() {
        MappingEngine.forget(update);
        super.onDestroy();
    }
    private void render() {
        Tile tile = getQsTile();
        if (tile == null) return;
        String info = MappingEngine.busy ? "正在切换" : MappingEngine.checking ? "正在检查"
                : MappingEngine.running ? engine.session() : engine.pending() ? "点按恢复背屏"
                : engine.activeTarget() == null ? "选择目标" : engine.name();
        tile.setLabel("背屏映射");
        tile.setSubtitle(info);
        tile.setContentDescription("背屏映射，" + info);
        tile.setIcon(android.graphics.drawable.Icon.createWithResource(this,R.drawable.backpad_tile));
        tile.setState(MappingEngine.running ? Tile.STATE_ACTIVE : Tile.STATE_INACTIVE);
        tile.updateTile();
    }
    @Override public void onClick() {
        if (isLocked()) unlockAndRun(this::toggle);
        else toggle();
    }
    private void toggle() {
        if (MappingEngine.busy) return;
        if (MappingEngine.checking) {
            MappingEngine.commands.execute(() -> MappingEngine.ui.post(() -> {
                if (engine.pending()) engine.execute(false,null);
            }));
            return;
        }
        if (!engine.pending() && engine.activeTarget() == null) {
            Intent intent = new Intent(this,MainActivity.class).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK | Intent.FLAG_ACTIVITY_CLEAR_TOP);
            if (android.os.Build.VERSION.SDK_INT >= 34)
                startActivityAndCollapse(PendingIntent.getActivity(this,0,intent,PendingIntent.FLAG_IMMUTABLE));
            else startActivityAndCollapse(intent);
        } else engine.toggle();
    }
}
