package dev.hyperback.gestures;

import android.app.Activity;
import android.content.Intent;
import android.content.ComponentName;
import android.os.Bundle;
import android.provider.Settings;

public final class DeveloperTilePreferences extends Activity {
    @Override protected void onCreate(Bundle state) {
        super.onCreate(state);
        ComponentName tile = getIntent().getParcelableExtra(Intent.EXTRA_COMPONENT_NAME);
        String service = tile != null && getPackageName().equals(tile.getPackageName()) ? tile.getClassName() : "";
        if (ChargingTile.Protect.class.getName().equals(service)) {
            openCharging("com.miui.powercenter.nightcharge.ChargerProtectActivity");
        } else if (DeveloperTile.class.getName().equals(service)) {
            openDeveloper();
        } else {
            startActivity(new Intent(this,SettingsActivity.class));
        }
        finish();
    }

    private void openCharging(String activity) {
        try {
            startActivity(new Intent().setClassName("com.miui.securitycenter",activity));
        } catch (android.content.ActivityNotFoundException | SecurityException unavailable) {
            android.widget.Toast.makeText(this,"此固件的手机管家页面暂不可用",android.widget.Toast.LENGTH_LONG).show();
        }
    }

    private void openDeveloper() {
        boolean opened = false;
        Intent action = new Intent(Settings.ACTION_APPLICATION_DEVELOPMENT_SETTINGS).setPackage("com.android.settings");
        for (Intent candidate : new Intent[]{action,
                new Intent().setClassName("com.android.settings","com.android.settings.DevelopmentSettings"),
                new Intent().setClassName("com.android.settings","com.android.settings.Settings$DevelopmentSettingsDashboardActivity"),
                new Intent(Settings.ACTION_APPLICATION_DEVELOPMENT_SETTINGS)}) {
            try { startActivity(candidate); opened = true; break; }
            catch (android.content.ActivityNotFoundException | SecurityException ignored) { }
        }
        if (!opened) android.widget.Toast.makeText(this,"开发者选项页面不可用，请先单击磁贴开启",android.widget.Toast.LENGTH_LONG).show();
    }
}
