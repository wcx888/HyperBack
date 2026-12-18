package dev.hyperback.gestures;

import android.content.SharedPreferences;
import java.lang.reflect.Executable;
import java.util.Arrays;

final class SpeedIndicator {
    static ClassLoader loader;
    static Module module;
    static SharedPreferences prefs;
    static void install(Module m,ClassLoader l,SharedPreferences p) {
        module=m;loader=l;prefs=p;
        for(BaseHook feature:new BaseHook[]{NewNetworkSpeedStyle.INSTANCE,NewNetworkSpeed.INSTANCE,new NetworkSpeedSpacing(),new NetworkSpeedSec()}) {
            if(feature instanceof NetworkSpeedSec && !getBoolean("sec_unit"))continue;
            try { feature.init(); } catch(Throwable e) { Firmware.log("网速 "+feature.getClass().getSimpleName()+" "+e); }
        }
    }
    static String key(String name){return "net_hc_"+name.replace("system_ui_statusbar_network_speed_","");}
    static boolean getBoolean(String key){return prefs.getBoolean(key(key),false);}
    static int getInt(String k,int def){return prefs.getInt(key(k),def);}
    static int getStringAsInt(String k,int def){return getInt(k,def);}
    static SharedPreferences getSharedPreferences(){return prefs;}
}

class HookParam {
    final Object receiver; final Object[] args;
    private Object result; boolean skip,failed;
    HookParam(Object v,Object[] a){receiver=v;args=a;}
    public Object getThisObject(){return receiver;}
    public Object[] getArgs(){return args;}
    public Object getResult(){return result;}
    public void setResult(Object v){result=v;skip=true;}
    public boolean isSkipped(){return skip;}
    public boolean getHasThrowable(){return failed;}
}
interface IMethodHook {
    default void before(HookParam p)throws Throwable {}
    default void after(HookParam p)throws Throwable {}
}
abstract class BaseHook {
    public abstract void init();
    // Hooks are installed once for this SystemUI process. HyperBack has no in-process unload.
    static void registerHotReloadCleanup(Runnable cleanup){}
    static void registerReceiverHotReloadCleanup(android.content.Context c,android.content.BroadcastReceiver receiver){}
    static java.lang.reflect.Field findFieldIfExists(Class<?> c,String name){
        for(;c!=null;c=c.getSuperclass()) try {
            var f=c.getDeclaredField(name);f.setAccessible(true);return f;
        } catch(NoSuchFieldException e){}
        return null;
    }
    static boolean getBooleanField(Object obj,String name){return (Boolean)Firmware.field(obj,name);}
    static Object getObjectField(Object obj,String field){ return Firmware.field(obj,field); }
    static Object callMethod(Object obj,String name,long delay){return Firmware.call(obj,name,new Class<?>[]{long.class},delay);}
    static Class<?> findClassIfExists(String n){try{return SpeedIndicator.loader.loadClass(n);}catch(ClassNotFoundException e){return null;}}
    static Object findAndHookMethod(Object type,String name,Object... args){
        Class<?> owner=type instanceof Class<?> c?c:findClassIfExists((String)type);
        try {return installHook(owner.getDeclaredMethod(name,Arrays.copyOf(args,args.length-1,Class[].class)),(IMethodHook)args[args.length-1]);}
        catch(NoSuchMethodException e){throw new IllegalArgumentException(e);}
    }
    static Object installHook(Executable method,IMethodHook hook){
        return SpeedIndicator.module.hook(method).intercept(chain->{
            HookParam p=new HookParam(chain.getThisObject(),chain.getArgs().toArray());
            try {hook.before(p);}catch(Throwable e){Firmware.log("网速回调 "+e);return chain.proceed();}
            try {return p.skip?p.getResult():chain.proceed(p.args);}
            catch(Throwable e){p.failed=true;throw e;}
            finally {try{hook.after(p);}catch(Throwable e){Firmware.log("网速回调 "+e);}}
        });
    }
}
