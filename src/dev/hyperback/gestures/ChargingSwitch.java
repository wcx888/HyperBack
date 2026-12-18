package dev.hyperback.gestures;

import android.app.ActivityManager;
import android.app.KeyguardManager;
import android.content.*;
import android.net.Uri;
import android.os.Build;
import android.os.Bundle;
import android.os.Handler;
import android.provider.Settings;

final class ChargingSwitch {
    static final String ACTION = "dev.hyperback.gestures.CHARGING_SWITCH";
    static final String WIRED_FLAG = "key_fast_charge_enabled";
    static final String PROTECT_MODE = "security_pc_secure_protect_mode_key";
    private static final String LOW_FLAG = "pc_low_battery_fast_charge";
    private static final String WIRED_MODE = "pc_key_wired_charge_mode";
    private static final String WIRED_DEFAULT = "key_fast_charge_enabled_default";
    private static final String STANDARD = "WIRED_STANDARD", FAST = "WIRED_TOP_SPEED_FAST";
    private static final Uri STORE = Uri.parse("content://0@com.miui.securitycenter.remoteprovider");
    static final int UNAVAILABLE = -1, OFF = 0, ON = 1, OTHER = 2;

    static void register(Context context,Handler worker) {
        context.registerReceiver(new BroadcastReceiver() {
            @Override public void onReceive(Context c,Intent request) {
                setResultCode(UNAVAILABLE);
                setResultData("充电设置暂不可用");
                boolean toggle = request.getBooleanExtra("toggle",false);
                Boolean enabled = request.hasExtra("enabled") ? request.getBooleanExtra("enabled",false) : null;
                try {
                    if (!Integer.valueOf(0).equals(Firmware.call(ActivityManager.class,"getCurrentUser"))
                            || ((toggle || enabled != null) && c.getSystemService(KeyguardManager.class).isDeviceLocked())) return;
                    Bundle features = c.getContentResolver().call(Config.URI,"features",null,null);
                    if (features == null || features.getBoolean("safe")) return;
                    ContentResolver resolver=c.getContentResolver();
                    setResultCode(profile(resolver,toggle,enabled));
                } catch (RuntimeException | LinkageError error) {
                    Firmware.log("Battery protection: "+error);
                    setResultData(error instanceof SecurityException
                            ? "系统拒绝访问手机管家充电设置" : "切换未确认，可长按打开手机管家检查");
                }
            }
        },new IntentFilter(ACTION),DeveloperSwitch.PERMISSION,worker,Context.RECEIVER_EXPORTED);
    }

    private static boolean wiredSupported() {
        Class<?> properties=Firmware.type("android.os.SystemProperties",null);
        return Boolean.TRUE.equals(Firmware.call(properties,"getBoolean",
                new Class<?>[]{String.class,boolean.class},"persist.vendor.accelerate.charge",false))
                || "odin".equals(Build.DEVICE) || "pissarropro".equals(Build.DEVICE)
                || "zeus".equals(Build.DEVICE) || "pissarroinpro".equals(Build.DEVICE);
    }

    private static int profile(ContentResolver resolver,boolean toggle,Boolean enabled) {
        Class<?> properties=Firmware.type("android.os.SystemProperties",null);
        int support=(int)Firmware.call(properties,"getInt",
                new Class<?>[]{String.class,int.class},"persist.vendor.smartchg",0);
        if ((support & 16)==0 || !wiredSupported()) return UNAVAILABLE;
        String mode=readMode(resolver);
        if (!STANDARD.equals(mode) && !FAST.equals(mode) && !"WIRED_LOW_FAST".equals(mode)) return UNAVAILABLE;
        String oldProtect=Settings.Secure.getString(resolver,PROTECT_MODE);
        int protection=Settings.Secure.getInt(resolver,PROTECT_MODE,1);
        int state=protection==2 && STANDARD.equals(mode) ? ON
                : protection==0 && FAST.equals(mode) ? OFF : OTHER;
        if (!toggle && enabled == null) return state;
        boolean protect=enabled != null ? enabled : state!=ON;
        if (state == (protect ? ON : OFF)) return state;
        String requestedMode=protect ? STANDARD : FAST;
        int requestedProtection=protect ? 2 : 0;
        int expected=protect ? 0 : 1;
        boolean oldDefault=readDefault(resolver);
        String oldFlag=Settings.Secure.getString(resolver,WIRED_FLAG);
        String oldLow=Settings.Secure.getString(resolver,LOW_FLAG);
        try {
            // Same four values written by ChargeFeatureFragment's shared switch implementation.
            putMode(resolver,requestedMode);
            putDefault(resolver,!protect);
            if (!Settings.Secure.putInt(resolver,WIRED_FLAG,expected)
                    || !Settings.Secure.putInt(resolver,LOW_FLAG,0)
                    || !Settings.Secure.putInt(resolver,PROTECT_MODE,requestedProtection)
                    || !requestedMode.equals(readMode(resolver)) || readDefault(resolver)==protect
                    || Settings.Secure.getInt(resolver,WIRED_FLAG,-1)!=expected
                    || Settings.Secure.getInt(resolver,LOW_FLAG,-1)!=0
                    || Settings.Secure.getInt(resolver,PROTECT_MODE,-1)!=requestedProtection) {
                throw new IllegalStateException("Combined charge profile write not confirmed");
            }
        } catch (RuntimeException error) {
            restore(() -> putMode(resolver,mode));
            restore(() -> putDefault(resolver,oldDefault));
            restore(() -> Settings.Secure.putString(resolver,WIRED_FLAG,oldFlag));
            restore(() -> Settings.Secure.putString(resolver,LOW_FLAG,oldLow));
            restore(() -> Settings.Secure.putString(resolver,PROTECT_MODE,oldProtect));
            throw error;
        }
        try {
            resolver.notifyChange(Uri.withAppendedPath(Uri.parse("content://com.miui.securitycenter.remoteprovider"),WIRED_MODE),null);
        } catch (RuntimeException error) {
            Firmware.log("Wired charge preference notification: "+error);
        }
        return protect ? ON : OFF;
    }

    private static void restore(Runnable write) {
        try { write.run(); }
        catch (RuntimeException error) { Firmware.log("Restore previous charge profile: "+error); }
    }

    private static Bundle preference(ContentResolver resolver,String operation,String key,int type,Object value) {
        Bundle args=new Bundle();
        args.putString("key",key);
        args.putInt("type",type);
        String slot="GET".equals(operation) ? "default" : "value";
        if (value instanceof String text) args.putString(slot,text);
        else args.putBoolean(slot,(boolean)value);
        return resolver.call(STORE,"callPreference",operation,args);
    }

    private static String readMode(ContentResolver resolver) {
        Bundle result=preference(resolver,"GET",WIRED_MODE,2,STANDARD);
        if (result==null || !result.containsKey(WIRED_MODE)) throw new IllegalStateException("Phone Manager mode store unavailable");
        return result.getString(WIRED_MODE,"");
    }

    private static boolean readDefault(ContentResolver resolver) {
        Bundle result=preference(resolver,"GET",WIRED_DEFAULT,1,false);
        if (result==null || !result.containsKey(WIRED_DEFAULT)) throw new IllegalStateException("Phone Manager default store unavailable");
        return result.getBoolean(WIRED_DEFAULT);
    }

    private static void putMode(ContentResolver resolver,String value) {
        preference(resolver,"SET",WIRED_MODE,2,value);
    }

    private static void putDefault(ContentResolver resolver,boolean value) {
        preference(resolver,"SET",WIRED_DEFAULT,1,value);
    }

}
