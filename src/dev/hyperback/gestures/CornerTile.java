package dev.hyperback.gestures;

import android.content.Intent;
import android.service.quicksettings.TileService;

public class CornerTile extends TileService {
    @Override public void onClick() {
        if (isLocked()) unlockAndRun(this::toggle);
        else toggle();
    }

    private void toggle() {
        sendBroadcast(new Intent("dev.hyperback.gestures.CORNER")
                .setPackage("com.android.systemui")
                .putExtra("mode",this instanceof Right ? 4 : 3));
    }

    public static final class Right extends CornerTile {}
}
