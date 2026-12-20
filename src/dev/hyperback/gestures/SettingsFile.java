package dev.hyperback.gestures;

import android.content.*;
import android.net.Uri;
import java.util.*;
import java.io.*;
import java.nio.charset.StandardCharsets;
import org.json.JSONObject;
import com.leaf.hyperdragshare.gestures.config.ConfigStore;
import com.leaf.hyperdragshare.gestures.config.ConfigContract;

final class SettingsFile {
    private static final Set<String> flags=Set.of("tap","mback_haptic","regions","corner_regions","hide_pill","immersive","immersive_all",
            "charge_screen","charge_lock_only",RearDisplayRules.MASTER,RearDisplayRules.SMART,RearDisplayRules.FLIP,
            RearDisplayRules.FLIP_BACK_OFF,RearCharge.ENABLED,RearCharge.KEEP,RearCharge.AMBIENT,RearFlip.LOCK_WALLPAPER,
            CornerRanges.ENABLED,DualMobileSignal.ENABLED,GameFollowUp.ENABLED,ScreenHold.DOUBLE_TAP,
            "gesture.haptic","gesture.fan_shadow","gesture.fan_animations_enabled","gesture.bottom_trigger_haptic",
            "gesture."+ConfigContract.KEY_BOTTOM_LEFT_ENABLED,"gesture."+ConfigContract.KEY_BOTTOM_RIGHT_ENABLED,
            "gesture."+ConfigContract.KEY_BOTTOM_PORTRAIT_ENABLED,"gesture."+ConfigContract.KEY_BOTTOM_LANDSCAPE_ENABLED,
            "gesture."+ConfigContract.KEY_BOTTOM_PORTRAIT_FULLSCREEN,"gesture."+ConfigContract.KEY_BOTTOM_LANDSCAPE_FULLSCREEN,
            "gesture."+ConfigContract.KEY_BOTTOM_PORTRAIT_HONEYCOMB_FREEFORM,"gesture."+ConfigContract.KEY_BOTTOM_LANDSCAPE_HONEYCOMB_FREEFORM,
            "gesture."+ConfigContract.KEY_HONEYCOMB_ENABLED,"gesture."+ConfigContract.KEY_HONEYCOMB_FOLLOW_FINGER);
    private static boolean valid(String k,Object v) {
        if(flags.contains(k))return v instanceof Boolean;
        if(!(v instanceof Integer n))return false;
        return switch(k) {
            case "charge_style","side",RearDisplayRules.RULE -> n>=0 && n<=2;
            case RearDisplayRules.START,RearDisplayRules.END -> n>=0 && n<1440;
            case RearCharge.STYLE -> n==0 || n==1;
            case "corner_size" -> n>=55 && n<=90;
            case Config.SIDEBAR_MODE -> n>=0 && n<=3;
            case Config.SCREEN_HOLD_MINUTES -> n>=0 && n<6000;
            case CornerRanges.BACK,CornerRanges.BOTTOM -> n>=0 && n<=160;
            default -> k.matches("binding_[0-3]_[0-3]|corner_swipe_[0-2]") && n>=0 && n<Bindings.KEYS.length
                    && !Bindings.needsTarget(Bindings.KEYS[n]) && Bindings.available(n,k.startsWith("corner")?3:k.charAt(k.length()-1)-'0');
        };
    }
    private static Map<String,Object> snapshot(Context c) {
        Map<String,Object> out=new TreeMap<>();
        Config.preferences(c).getAll().forEach((k,v)->{if(!k.startsWith("gesture.")&&valid(k,v)) out.put(k,v);});
        new ConfigStore(c).preferences().getAll().forEach((k,v)->{if(valid("gesture."+k,v))out.put("gesture."+k,v);});
        return out;
    }
    static void export(Context c,Uri file) throws Exception {
        var data=new JSONObject().put("format","HyperBack/1").put("settings",new JSONObject(snapshot(c)));
        try(var out=c.getContentResolver().openOutputStream(file,"wt")) {
            if(out==null)throw new IOException("无法写入");
            out.write(data.toString(2).getBytes(StandardCharsets.UTF_8));
        }
    }
    static Map<String,Object> read(Context c,Uri file) throws Exception {
        ByteArrayOutputStream raw=new ByteArrayOutputStream();
        try(var in=c.getContentResolver().openInputStream(file)) {
            if(in==null)throw new IOException("无法读取");
            byte[] buf=new byte[4096];
            for(int n;(n=in.read(buf))!=-1;) {
                if(raw.size()+n>65536)throw new IOException("文件过大");
                raw.write(buf,0,n);
            }
        }
        var data=new JSONObject(raw.toString("UTF-8"));
        if(!"HyperBack/1".equals(data.getString("format")))throw new IOException("备份格式不匹配");
        var values=data.getJSONObject("settings");
        var current=snapshot(c);
        Map<String,Object> diff=new TreeMap<>();
        for(var it=values.keys();it.hasNext();) {
            String key=it.next(); Object value=values.get(key);
            if(!valid(key,value))throw new IOException("含有不支持的设置");
            if(!value.equals(current.get(key))) diff.put(key,value);
        }
        return diff;
    }
    static String summary(Map<String,Object> diff) {
        int gestures=0,rear=0;
        for(String k:diff.keySet()) {
            if(k.startsWith("gesture.")||k.startsWith("binding_"))gestures++;
            if(k.startsWith("rear_"))rear++;
        }
        return "手势与动作 "+gestures+" 项，背屏 "+rear+" 项，其他 "+(diff.size()-gestures-rear)+" 项。只覆盖备份内的选项。启动配置、权限、应用目标和日志不会导入。";
    }
    static void merge(Context c,Map<String,Object> diff) {
        var main=Config.preferences(c).edit();
        var secondary=new ConfigStore(c).preferences().edit();
        diff.forEach((key,value)->{
            boolean other=key.startsWith("gesture.");
            var edit=other?secondary:main;
            String k=other?key.substring(8):key;
            if(value instanceof Boolean b)edit.putBoolean(k,b);else edit.putInt(k,(Integer)value);
        });
        main.apply(); secondary.apply();
        c.getContentResolver().notifyChange(ConfigContract.RUNTIME_URI,null);
    }
}
