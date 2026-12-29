package dev.hyperback.gestures;

import android.content.*;
import android.database.Cursor;
import android.net.Uri;
import android.os.Bundle;
import com.leaf.hyperdragshare.gestures.xposed.CenteredFreeformOptions;

public final class Config extends ContentProvider {
    static final String SCREEN_HOLD_MINUTES = "screen_hold_minutes";
    static int screenHoldMinutes(SharedPreferences prefs) {
        return Math.max(0,Math.min(99*60+59,prefs.getInt(SCREEN_HOLD_MINUTES,0)));
    }
    static final String SIDEBAR_MODE = "sidebar_mode";
    static final int SIDEBAR_SYSTEM = 0, SIDEBAR_AUTO = 2, SIDEBAR_HIDDEN = 3;
    static int sidebarMode(SharedPreferences prefs) {
        return switch (prefs.getInt(SIDEBAR_MODE,SIDEBAR_SYSTEM)) {
            case 1, SIDEBAR_AUTO -> SIDEBAR_AUTO;
            case SIDEBAR_HIDDEN -> SIDEBAR_HIDDEN;
            default -> SIDEBAR_SYSTEM;
        };
    }
    static final String CORNER_BOUNDS = "dev.hyperback.gestures.CORNER_BOUNDS";
    static final Uri URI = Uri.parse("content://dev.hyperback.gestures.config/gestures");
    static Uri topic(String group) { return Uri.withAppendedPath(URI,group); }
    static synchronized SharedPreferences preferences(Context context) {
        Context device = context.createDeviceProtectedStorageContext();
        SharedPreferences prefs = device.getSharedPreferences("gestures", Context.MODE_PRIVATE);
        if (!context.getSystemService(android.os.UserManager.class).isUserUnlocked()) return prefs;
        if (!prefs.getBoolean("device_migrated", false)) {
            SharedPreferences oldPrefs = context.getSharedPreferences("gestures", Context.MODE_PRIVATE);
            SharedPreferences.Editor migration = prefs.edit();
            for (java.util.Map.Entry<String, ?> e : oldPrefs.getAll().entrySet()) {
                if (e.getValue() instanceof Boolean b) migration.putBoolean(e.getKey(), b);
                if (e.getValue() instanceof Integer i) migration.putInt(e.getKey(), i);
                if (e.getValue() instanceof String s) migration.putString(e.getKey(), s);
            }
            migration.putBoolean("device_migrated", true).commit();
        }
        if (!prefs.contains("corner_regions")) {
            var migration = prefs.edit();
            boolean expanded = false;
            boolean oldRegions = prefs.getBoolean("regions",false);
            for (int zone=0; zone<3; zone++) {
                int index = Bindings.index(prefs,oldRegions ? zone : 3,Bindings.SWIPE_DOWN);
                migration.putInt(Bindings.cornerKey(zone),index);
                expanded |= index != Bindings.SYSTEM_INDEX;
            }
            migration.putBoolean("corner_regions",expanded && prefs.getBoolean("tap",true)).apply();
        }
        if (!prefs.contains(RearDisplayRules.MASTER)) {
            prefs.edit().putBoolean(RearDisplayRules.MASTER,prefs.getBoolean(RearDisplayRules.SMART,false)).apply();
        }
        if (prefs.getBoolean("imported", false)) return prefs;
        SharedPreferences.Editor edit = prefs.edit();
        Uri previous = Uri.parse("content://io.local.hyperback.config/gestures");
        try {
            Bundle old = context.getContentResolver().call(previous, "read", null, null);
            if (old != null) {
                edit.putBoolean("tap", old.getBoolean("tap", true));
                int[] keys = old.getIntArray("keys");
                if (keys != null && keys.length == 9) {
                    for (int i = 0; i < keys.length; i++)
                        for (int j = 0; j < 4; j++)
                            if (Bindings.KEYS[j] == keys[i]) edit.putInt(Bindings.key(i / 3, i % 3), j);
                }
            }
        } catch (IllegalArgumentException | SecurityException ignored) {
            // Fresh install or old package unavailable.
        }
        edit.putBoolean("imported", true).apply();
        return prefs;
    }
    static final int MIN_CORNER_SIZE = 55, MAX_CORNER_SIZE = 90, DEFAULT_CORNER_SIZE = 72;
    static int cornerSize(SharedPreferences prefs) {
        return Math.max(MIN_CORNER_SIZE,Math.min(MAX_CORNER_SIZE,prefs.getInt("corner_size",DEFAULT_CORNER_SIZE)));
    }
    static int chargeStyle(SharedPreferences prefs) {
        return Math.max(0,Math.min(2,prefs.getInt("charge_style",prefs.getBoolean("alpha_charge",false) ? 2 : 0)));
    }
    @Override public boolean onCreate() { return true; }
    @Override public Bundle call(String method, String arg, Bundle extras) {
        if (CenteredFreeformOptions.ENABLED.equals(method)) {
            if (!"com.android.systemui".equals(getCallingPackage())) return null;
            SharedPreferences prefs = preferences(getContext());
            Bundle state = new Bundle();
            state.putBoolean(method,!prefs.getBoolean("safe_mode",false) && prefs.getBoolean(method,true));
            return state;
        }
        if (DualMobileSignal.ENABLED.equals(method)) {
            if (!"com.android.systemui".equals(getCallingPackage())) return null;
            SharedPreferences prefs = preferences(getContext());
            Bundle state = new Bundle();
            state.putBoolean(method,!prefs.getBoolean("safe_mode",false) && prefs.getBoolean(method,false));
            return state;
        }
        if (GameFollowUp.ENABLED.equals(method)) {
            if (!GameFollowUp.PACKAGE.equals(getCallingPackage())) return null;
            SharedPreferences prefs = preferences(getContext());
            Bundle state = new Bundle();
            state.putBoolean("enabled", !prefs.getBoolean("safe_mode",false)
                    && prefs.getBoolean(GameFollowUp.ENABLED,false));
            return state;
        }
        if ("logging".equals(method)) {
            Bundle state = new Bundle();
            state.putBoolean("enabled",preferences(getContext()).getBoolean("record_logs",false));
            return state;
        }
        if ("features".equals(method)) {
            SharedPreferences prefs = preferences(getContext());
            Bundle result = new Bundle();
            boolean safe = prefs.getBoolean("safe_mode",false);
            result.putBoolean("safe",safe);
            boolean rearCharge = !safe && prefs.getBoolean(RearCharge.ENABLED,false);
            result.putBoolean(RearCharge.ENABLED,rearCharge);
            result.putBoolean(RearCharge.KEEP,rearCharge && prefs.getBoolean(RearCharge.KEEP,false));
            result.putBoolean(RearCharge.AMBIENT,rearCharge && prefs.getBoolean(RearCharge.AMBIENT,true));
            result.putInt(RearCharge.STYLE,RearCharge.style(prefs));
            result.putBoolean(RearFlip.LOCK_WALLPAPER,!safe && prefs.getBoolean(RearFlip.LOCK_WALLPAPER,false));
            result.putBoolean(RearDisplayRules.MASTER,!safe && prefs.getBoolean(RearDisplayRules.MASTER,false));
            result.putBoolean(RearDisplayRules.SMART,prefs.getBoolean(RearDisplayRules.SMART,false));
            result.putBoolean(RearDisplayRules.FLIP,prefs.getBoolean(RearDisplayRules.FLIP,false));
            result.putBoolean(RearDisplayRules.FLIP_BACK_OFF,prefs.getBoolean(RearDisplayRules.FLIP_BACK_OFF,true));
            result.putInt(RearDisplayRules.RULE,prefs.getInt(RearDisplayRules.RULE,RearDisplayRules.ALL_DAY));
            result.putInt(RearDisplayRules.START,RearDisplayRules.minute(prefs.getInt(RearDisplayRules.START,RearDisplayRules.DEFAULT_START)));
            result.putInt(RearDisplayRules.END,RearDisplayRules.minute(prefs.getInt(RearDisplayRules.END,RearDisplayRules.DEFAULT_END)));
            result.putInt(SCREEN_HOLD_MINUTES,screenHoldMinutes(prefs));
            result.putBoolean(ScreenHold.DOUBLE_TAP,prefs.getBoolean(ScreenHold.DOUBLE_TAP,true));
            result.putInt(SIDEBAR_MODE,safe ? 0 : sidebarMode(prefs));
            result.putBoolean("cornerPaused",safe);
            boolean cornerRegions = !safe && prefs.getBoolean("corner_regions",false);
            result.putBoolean("cornerRegions",cornerRegions);
            result.putInt("side",safe || cornerRegions ? 0 : prefs.getInt("side",0));
            result.putInt("cornerSize",cornerSize(prefs));
            int style = safe || prefs.getBoolean("charge_lock_only",false) ? 0 : chargeStyle(prefs);
            result.putBoolean("charge",style != 0);
            result.putBoolean("chargeScreen",style != 0 && prefs.getBoolean("charge_screen",true));
            result.putInt("chargeStyle",style);
            return result;
        }
        if ("native_corners".equals(method)) {
            String caller = getCallingPackage();
            if (!NativeCornerGestures.SYSTEM_UI.equals(caller) && !NativeCornerGestures.isLauncher(caller)) return null;
            Bundle state = new Bundle();
            writeCornerRanges(state,preferences(getContext()));
            return state;
        }
        if ("visual".equals(method)) {
            SharedPreferences prefs = preferences(getContext());
            Bundle state = new Bundle();
            boolean safe = prefs.getBoolean("safe_mode",false);
            boolean hidden = !safe && prefs.getBoolean("hide_pill", false);
            boolean full = !safe && !hidden && prefs.getBoolean("immersive_all", false);
            boolean takeover = !safe && prefs.getBoolean("tap",true);
            state.putBoolean("takeover",takeover);
            if (takeover) {
                int[] keys = Bindings.keys(prefs);
                state.putBoolean("nativeDouble",Bindings.hasSystemDefault(keys,Bindings.DOUBLE));
                state.putBoolean("nativeHold",Bindings.hasSystemDefault(keys,Bindings.HOLD));
            }
            state.putBoolean("onlyBar", full);
            state.putBoolean("hidden",hidden);
            state.putBoolean("active", !safe && !hidden && (full || prefs.getBoolean("immersive",false)));
            return state;
        }
        int uid = android.os.Binder.getCallingUid();
        if (uid != android.os.Process.myUid() && uid != 1000 && uid != 0 && uid != 2000) return null;
        if (!"read".equals(method)) return null;
        Bundle result = new Bundle();
        SharedPreferences prefs = preferences(getContext());
        boolean safe = prefs.getBoolean("safe_mode",false);
        result.putBoolean("mback_haptic",!safe && prefs.getBoolean("tap",true) && prefs.getBoolean("mback_haptic",false));
        result.putBoolean("tap",!safe && prefs.getBoolean("tap",true));
        if(!safe){
            ProtectionModule.export(prefs,result);
            result.putString(ProtectionModule.TASK,prefs.getString(ProtectionModule.TASK,""));
            result.putString(ProtectionModule.LIVE,prefs.getString(ProtectionModule.LIVE,""));
        }
        result.putBoolean(CastScreenKeep.ENABLED,!safe && prefs.getBoolean(CastScreenKeep.ENABLED,false));
        result.putBoolean(CrossAppFreeform.ENABLED,
                !prefs.getBoolean("safe_mode",false) && prefs.getBoolean(CrossAppFreeform.ENABLED,false));
        result.putBoolean(CenteredFreeformOptions.ENABLED,!safe && prefs.getBoolean(CenteredFreeformOptions.ENABLED,true));
        result.putBoolean("cornerRegions",!safe && prefs.getBoolean("corner_regions",false));
        result.putIntArray("keys", Bindings.keys(prefs));
        result.putBoolean("regions", prefs.getBoolean("regions", false));
        String[] apps = new String[3*Bindings.COUNT];
        for (int i = 0; i < apps.length; i++)
            apps[i] = prefs.getString("app_" + Bindings.key(prefs.getBoolean("regions", false) ? i / Bindings.COUNT : 3, i % Bindings.COUNT),
                    prefs.getString("app_" + Bindings.key(1,i % Bindings.COUNT), ""));
        result.putStringArray("apps", apps);
        if (android.os.Build.VERSION.SDK_INT < 33 && !safe && prefs.getBoolean(ThumbPalette.ENABLED,false)) {
            int[] slots = new int[ThumbPalette.total(prefs.getBoolean(ThumbPalette.HONEYCOMB,false))];
            String[] targets = new String[slots.length];
            String[] names = new String[slots.length];
            int windows = 0;
            for (int i = 0; i < slots.length; i++) {
                if (prefs.getBoolean(ThumbPalette.windowKey(i),false)) windows |= 1<<i;
                slots[i] = ThumbPalette.index(prefs,i);
                names[i] = ThumbPalette.name(prefs,i);
                targets[i] = prefs.getString("app_"+ThumbPalette.key(i),"");
            }
            result.putIntArray("thumb_slots",slots);
            result.putInt("thumb_windows",windows);
            result.putStringArray("thumb_targets",targets);
            result.putStringArray("thumb_names",names);
            result.putInt("thumb_sides",(prefs.getBoolean(ThumbPalette.LEFT,true) ? 1 : 0)
                    | (prefs.getBoolean(ThumbPalette.RIGHT,true) ? 2 : 0));
            result.putBoolean(ThumbPalette.AVOID_GAMES,prefs.getBoolean(ThumbPalette.AVOID_GAMES,true));
        }
        writeCornerRanges(result,prefs);
        return result;
    }
    private static void writeCornerRanges(Bundle state,SharedPreferences prefs) {
        if (prefs.getBoolean("safe_mode",false) || !prefs.getBoolean(CornerRanges.ENABLED,false)) return;
        for (String key : new String[]{CornerRanges.BACK,CornerRanges.BOTTOM})
            state.putInt(key,CornerRanges.clamp(prefs.getInt(key,CornerRanges.DEFAULT)));
    }

    @Override public Cursor query(Uri u,String[] p,String s,String[] a,String o) {
        if(android.os.Binder.getCallingUid()!=android.os.Process.SYSTEM_UID || u.getPath()==null) return null;
        var settings=preferences(getContext());
        if("/dock/string/prefs_key_home_dock_unlock_style".equals(u.getPath())){
            var result=new android.database.MatrixCursor(new String[]{"value"});
            result.addRow(new Object[]{settings.getString("home_dock_unlock_style","daybreak")});
            return result;
        }
        if(!"/dock/dock_geometry".equals(u.getPath()))return null;
        var result=new android.database.MatrixCursor(new String[]{"custom_enable","add_blur","bg_color","bg_height",
            "margin_horizontal","margin_bottom","bg_radius","home_mode","bg_opacity"});
        var values=settings.getAll();
        result.addRow(new Object[]{Boolean.TRUE.equals(values.get("home_dock_bg_custom_enable"))?1:0,
            values.get("home_dock_add_blur"),0,values.get("home_dock_bg_height"),values.get("home_dock_bg_margin_horizontal"),
            values.get("home_dock_bg_margin_bottom"),values.get("home_dock_bg_radius"),0,settings.getInt("home_dock_bg_opacity",100)});
        return result;
    }
    @Override public String getType(Uri u) { return null; }
    @Override public Uri insert(Uri u,ContentValues v) { throw new UnsupportedOperationException(); }
    @Override public int update(Uri u,ContentValues v,String s,String[] a) { throw new UnsupportedOperationException(); }
    @Override public int delete(Uri u,String s,String[] a) { throw new UnsupportedOperationException(); }
}
