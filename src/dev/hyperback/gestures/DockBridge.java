package dev.hyperback.gestures;
import android.content.*;
import java.lang.reflect.*;
import java.util.*;
import java.util.concurrent.ConcurrentHashMap;

final class DockBridge {
    static Module module;
    static ClassLoader loader;
    static SharedPreferences prefs;
    static final String HIDE_CLEAR="home_layout_recents_hide_clear", NO_CLEAR="home_layout_recents_no_clear";
    static int clearMode(SharedPreferences p){
        return p.getBoolean(NO_CLEAR,false)?2:p.getBoolean(HIDE_CLEAR,false)?1:0;
    }
    static boolean requested(SharedPreferences p) {
        return p!=null && !p.getBoolean("safe_mode",false) && (p.getBoolean("home_dock_bg_custom_enable",false)
            || p.getBoolean("home_dock_unlock_hotseat",false) || p.getBoolean("home_dock_icon_title",false)
            || clearMode(p)!=0);
    }
    static void install(Module host,ClassLoader cl,SharedPreferences p,String process) {
        if(android.os.Build.VERSION.SDK_INT<34 || !requested(p))return;
        module=host;loader=cl;prefs=p;
        if ("android".equals(process)) {
            new HomeDockWindow().init();
            if(p.getBoolean("home_dock_bg_custom_enable",false))new HomeUnlockTransitionOS4().init();
        } else if ("com.android.systemui".equals(process) && p.getBoolean("home_dock_bg_custom_enable",false)) {
            new DockGlassRendererSystemUI().init();
        } else if ("com.miui.home".equals(process) && android.os.Process.is64Bit()) {
            com.sevtinge.hyperceiler.libhook.rules.home.other.NativeHomeHooksOS4.install(p.getBoolean("home_dock_bg_custom_enable",false),p.getInt("home_dock_add_blur",1));
        }
    }
    static android.database.Cursor cursor(){
        var values=new HashMap<String,Object>();
        for(var entry:prefs.getAll().entrySet()){
            String key=entry.getKey();
            if(key.startsWith("home_dock_"))
                values.put("prefs_key_"+key,key.equals("home_dock_add_blur")?String.valueOf(entry.getValue()):entry.getValue());
        }
        int mode=clearMode(prefs);
        values.put("prefs_key_"+HIDE_CLEAR,mode==1);
        values.put("prefs_key_"+NO_CLEAR,mode==2);
        values.put("prefs_key_allow_hook",requested(prefs));
        return HomeLayoutPrefsSnapshot.cursorValues(values);
    }
    static Context context(){
        try {
            var c=Class.forName("android.app.ActivityThread");
            Object main=c.getMethod("currentActivityThread").invoke(null);
            return (Context)c.getMethod("getSystemContext").invoke(main);
        } catch(Exception e){return null;}
    }
    static <T> T getHotReloadRuntimeState(String k,Class<T> t){return null;}
    static void putHotReloadRuntimeState(String k,Object v){}
    static List<Field> getInstanceFields(Class<?> type){
        return Arrays.stream(type.getDeclaredFields()).filter(f->!Modifier.isStatic(f.getModifiers())).toList();
    }
    private static final Map<Class<?>,Class<?>> BOX=Map.of(int.class,Integer.class,boolean.class,Boolean.class,
        long.class,Long.class,float.class,Float.class,double.class,Double.class,short.class,Short.class,byte.class,Byte.class,char.class,Character.class);
    private record Key(Class<?> owner,String name,List<Class<?>> args){}
    private static final ConcurrentHashMap<Key,Method> cache=new ConcurrentHashMap<>();
    static Object invoke(Class<?> owner,Object receiver,String name,Object...args){
        ArrayList<Class<?>> types=new ArrayList<>(args.length);
        for(Object a:args)types.add(a==null?null:a.getClass());
        var method=cache.computeIfAbsent(new Key(owner,name,types),k->{
            for(Class<?> c=owner;c!=null;c=c.getSuperclass()){
                next:for(Method m:c.getDeclaredMethods()){
                    if(!m.getName().equals(name)||m.getParameterCount()!=args.length)continue;
                    var p=m.getParameterTypes();
                    for(int i=0;i<p.length;i++)
                        if(args[i]==null?p[i].isPrimitive():!BOX.getOrDefault(p[i],p[i]).isInstance(args[i]))continue next;
                    m.setAccessible(true);return m;
                }
            }
            throw new IllegalArgumentException(owner+"."+name+types);
        });
        try{return method.invoke(receiver,args);}
        catch(ReflectiveOperationException e){throw new IllegalStateException(e);}
    }
}
class PrefsBridge {
    private static final Map<String,Object> cache=new ConcurrentHashMap<>();
    static void putHookCache(String name,Object value){cache.put(name,value);}
    static SharedPreferences getSharedPreferences(){return DockBridge.prefs;}
    static boolean getBoolean(String n){return getBoolean(n,false);}
    static boolean getBoolean(String n,boolean d){return cache.get(n) instanceof Boolean b?b:DockBridge.prefs.getBoolean(n,d);}
    static int getInt(String n,int d){return cache.get(n) instanceof Integer i?i:DockBridge.prefs.getInt(n,d);}
    static int getStringAsInt(String n,int d){return cache.get(n) instanceof String v?Integer.parseInt(v):getInt(n,d);}
    static String getString(String n,String d){return DockBridge.prefs.getString(n,d);}
}
class ModuleLog {
    static void i(Object...parts){android.util.Log.i("HyperBack.Dock",Arrays.toString(parts));}
    static void w(Object...parts){android.util.Log.w("HyperBack.Dock",Arrays.toString(parts));}
    static void e(Object...parts){android.util.Log.e("HyperBack.Dock",Arrays.toString(parts));}
}
class XposedLog extends ModuleLog {}
