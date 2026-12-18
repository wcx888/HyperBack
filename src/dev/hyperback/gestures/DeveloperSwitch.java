package dev.hyperback.gestures;

import android.app.ActivityManager;
import android.app.KeyguardManager;
import android.content.*;
import android.os.Handler;
import android.os.UserManager;
import android.provider.Settings;

/** The module's signing permission restricts writes to HyperBack. */
final class DeveloperSwitch {
    static final String ACTION = "dev.hyperback.gestures.DEVELOPER_SWITCH";
    static final String PERMISSION = "dev.hyperback.gestures.permission.CONTROL_DEVELOPER_SWITCH";
    static final String SETTING = Settings.Global.DEVELOPMENT_SETTINGS_ENABLED;
    static final String USB_DEBUGGING = Settings.Global.ADB_ENABLED;
    static final int UNAVAILABLE = -1;

    static void register(Context context, Handler worker) {
        context.registerReceiver(new BroadcastReceiver() {
            @Override public void onReceive(Context c, Intent msg) {
                setResultCode(UNAVAILABLE);
                try {
                    android.os.Bundle state = c.getContentResolver().call(Config.URI,"features",null,null);
                    if (state != null && state.getBoolean("safe")) return;
                } catch (RuntimeException ignored) {}
                try {
                    UserManager users = c.getSystemService(UserManager.class);
                    if (!Integer.valueOf(0).equals(Firmware.call(ActivityManager.class,"getCurrentUser"))
                            || !users.isAdminUser() || users.hasUserRestriction(UserManager.DISALLOW_DEBUGGING_FEATURES)) return;
                    ContentResolver resolver = c.getContentResolver();
                    int previousDeveloper = Settings.Global.getInt(resolver,SETTING,0);
                    int previousUsb = Settings.Global.getInt(resolver,USB_DEBUGGING,0);
                    boolean enabled = previousDeveloper != 0 && previousUsb != 0;
                    boolean explicit = msg.hasExtra("enabled");
                    if (explicit || msg.getBooleanExtra("toggle",false)) {
                        if (c.getSystemService(KeyguardManager.class).isDeviceLocked()) return;
                        boolean desired = explicit ? msg.getBooleanExtra("enabled",false) : !enabled;
                        int requested = desired ? 1 : 0;
                        if ((previousDeveloper != requested || previousUsb != requested)
                                && !setProfile(resolver,requested)) {
                            Settings.Global.putInt(resolver,USB_DEBUGGING,previousUsb);
                            Settings.Global.putInt(resolver,SETTING,previousDeveloper);
                            Firmware.log("Developer options write not confirmed");
                            return;
                        }
                    }
                    setResultCode(Settings.Global.getInt(resolver,SETTING,0) != 0
                            && Settings.Global.getInt(resolver,USB_DEBUGGING,0) != 0 ? 1 : 0);
                } catch (RuntimeException error) { Firmware.log("Developer options: " + error); }
            }
        },new IntentFilter(ACTION),PERMISSION,worker,Context.RECEIVER_EXPORTED);
    }

    private static boolean setProfile(ContentResolver resolver,int requested) {
        String first = requested == 1 ? SETTING : USB_DEBUGGING;
        String second = requested == 1 ? USB_DEBUGGING : SETTING;
        return Settings.Global.putInt(resolver,first,requested)
                && Settings.Global.putInt(resolver,second,requested)
                && Settings.Global.getInt(resolver,SETTING,-1) == requested
                && Settings.Global.getInt(resolver,USB_DEBUGGING,-1) == requested;
    }
}
