package dev.hyperback.gestures;

import android.content.*;
import android.content.pm.ApplicationInfo;
import android.os.Binder;
import android.os.Handler;
import android.util.Log;

import java.lang.reflect.*;
import java.util.*;

// AppKeep 1.2, adapted to HyperBack's system-server entry and live configuration.
final class ProtectionModule {
    static final String TASK="keep_task_apps", LIVE="keep_live_apps";
    private final Module module;
    ProtectionModule(Module module){this.module=module;}
    static Set<String> apps(SharedPreferences prefs,String key){
        String list=prefs.getString(key,"");
        return list.isEmpty()?Set.of():Set.copyOf(Arrays.asList(list.split(",")));
    }
    void configure(android.os.Bundle state){
        only = read(state,"keep_main");
        roots = state==null?null:state.getBundle("keep_roots");
        protectedApps = read(state,TASK);
        enhancedApps = read(state,LIVE);
    }
    private static Set<String> read(android.os.Bundle state,String key){
        String data=state==null?null:state.getString(key);
        return data==null || data.isEmpty()?Set.of():Set.copyOf(Arrays.asList(data.split(",")));
    }
    private static final String WX = "com.tencent.mm";
    private static volatile Field processName;
    private volatile Set<String> only=Set.of();
    private volatile android.os.Bundle roots;
    static boolean mainOnly(SharedPreferences prefs,String pkg){
        return prefs.getBoolean("keep_only_"+pkg,WX.equals(pkg) ||
            (!apps(prefs,TASK).contains(pkg) && !apps(prefs,LIVE).contains(pkg)));
    }
    static void export(SharedPreferences prefs,android.os.Bundle out){
        Set<String> selected=new HashSet<>(apps(prefs,TASK));
        selected.addAll(apps(prefs,LIVE));
        selected.removeIf(pkg->!mainOnly(prefs,pkg));
        android.os.Bundle entries=new android.os.Bundle();
        for(String pkg:selected) entries.putString(pkg,prefs.getString("keep_root_"+pkg,""));
        out.putString("keep_main",String.join(",",selected));
        out.putBundle("keep_roots",entries);
    }
    static boolean matchesRoot(String pkg,String cls,String names,boolean launcher){
        if(WX.equals(pkg))return "com.tencent.mm.ui.LauncherUI".equals(cls);
        if(names==null || names.isEmpty())return launcher;
        return (","+names+",").contains(","+cls+",");
    }
    static boolean matchesProcess(String pkg,String proc,String declared){
        return (WX.equals(pkg)||declared==null?pkg:declared).equals(proc);
    }
    private static final String TAG = "AppKeep";
    private static final Set<Integer> BACKGROUND_POLICIES = Set.of(3, 11, 13, 14, 15, 17);
    private volatile Set<String> protectedApps = Set.of();
    private volatile Set<String> enhancedApps = Set.of();
    private final ThreadLocal<Boolean> recents = new ThreadLocal<>();
    private final ThreadLocal<Boolean> bulk = new ThreadLocal<>();

    void install(ClassLoader loader){
        try { installCleaner(loader); } catch (Exception | LinkageError e) { module.log(Log.WARN, TAG, "Cleaner hook unavailable", e); }
        try { installTasks(loader); } catch (Exception | LinkageError e) { module.log(Log.WARN, TAG, "Task hook unavailable", e); }
        try { installPriority(loader); } catch (Exception | LinkageError e) { module.log(Log.WARN, TAG, "Priority hook unavailable", e); }
        try { installWhitelist(loader); } catch (Exception | LinkageError e) { module.log(Log.WARN, TAG, "Whitelist hook unavailable", e); }
        try { installAndroidFreezer(loader); } catch (Exception | LinkageError e) { module.log(Log.WARN, TAG, "Android freezer hook unavailable", e); }
        try { installMiuiFreezer(loader); } catch (Exception | LinkageError e) { module.log(Log.WARN, TAG, "HyperOS freezer hook unavailable", e); }
        try { installSceneCleaner(loader); } catch (Exception | LinkageError e) { module.log(Log.WARN, TAG, "Scene cleaner hook unavailable", e); }
    }

    private void installCleaner(ClassLoader loader) throws ReflectiveOperationException {
        Class<?> record = Class.forName("com.android.server.am.ProcessRecord", false, loader);
        Class<?> manager = Class.forName("com.android.server.am.ProcessManagerService", false, loader);
        Class<?> cleaner = Class.forName("com.android.server.am.ProcessCleanerBase", false, loader);
        Field info = field(record, "info");
        Method kill = method(cleaner, "killOnce", record, int.class, String.class,
            boolean.class, manager, String.class, Handler.class, Context.class);
        module.hook(kill).intercept(chain -> {
            String pkg = processPackage(info, chain.getArg(0));
            int policy = (Integer) chain.getArg(1);
            if (pkg != null && ((protectedApps.contains(pkg) && (policy == 1 || policy == 7))
                    || (enhancedApps.contains(pkg) && BACKGROUND_POLICIES.contains(policy)))) {
                module.log(Log.INFO, TAG, "Blocked cleaner policy " + policy + " for " + pkg);
                return null;
            }
            return chain.proceed();
        });
        module.log(Log.INFO, TAG, "Cleaner hook ready");
    }

    private void installTasks(ClassLoader loader) throws ReflectiveOperationException {
        Class<?> atm = Class.forName("com.android.server.wm.ActivityTaskManagerService", false, loader);
        Class<?> root = Class.forName("com.android.server.wm.RootWindowContainer", false, loader);
        Class<?> task = Class.forName("com.android.server.wm.Task", false, loader);
        Class<?> recent = Class.forName("com.android.server.wm.RecentTasks", false, loader);
        Field context = field(atm, "mContext");
        Field rootField = field(atm, "mRootWindowContainer");
        Field component = field(task, "realActivity");
        Field intent = field(task, "intent");
        Method lookup = method(root, "anyTaskForId", int.class, int.class);
        module.hook(method(atm, "removeTask", int.class)).intercept(chain -> {
            Boolean before = recents.get();
            recents.set(isLauncherCall(context, chain.getThisObject()));
            try { return chain.proceed(); }
            finally { if (before == null) recents.remove(); else recents.set(before); }
        });
        module.hook(method(atm, "removeTask", int.class, String.class)).intercept(chain -> {
            if (Boolean.TRUE.equals(recents.get())) {
                try {
                    Object selected = lookup.invoke(rootField.get(chain.getThisObject()), chain.getArg(0), 1);
                    String pkg = taskPackage(selected, component, intent);
                    if (pkg != null && protectedApps.contains(pkg)) {
                        module.log(Log.INFO, TAG, "Blocked task removal " + pkg);
                        return false;
                    }
                } catch (ReflectiveOperationException | RuntimeException error) {
                    module.log(Log.WARN, TAG, "Task lookup failed", error);
                }
            }
            return chain.proceed();
        });
        module.hook(method(atm, "removeAllVisibleRecentTasks")).intercept(chain -> {
            Boolean before = bulk.get();
            bulk.set(isLauncherCall(context, chain.getThisObject()));
            try { return chain.proceed(); }
            finally { if (before == null) bulk.remove(); else bulk.set(before); }
        });
        module.hook(method(recent, "isVisibleRecentTask", task)).intercept(chain -> {
            if (Boolean.TRUE.equals(bulk.get())) {
                String pkg = taskPackage(chain.getArg(0), component, intent);
                if (pkg != null && protectedApps.contains(pkg)) return false;
            }
            return chain.proceed();
        });
        module.log(Log.INFO, TAG, "Task hooks ready");
    }

    private static boolean isLauncherCall(Field context, Object service) {
        try { return isLauncher((Context) context.get(service)); }
        catch (ReflectiveOperationException | RuntimeException e) { return false; }
    }

    private void installPriority(ClassLoader loader) throws ReflectiveOperationException {
        Class<?> record = Class.forName("com.android.server.am.ProcessRecord", false, loader);
        Class<?> parent = record.getSuperclass();
        Field info = field(record, "info");
        Method maxAdj = method(parent, "getMaxAdj");
        module.hook(maxAdj).intercept(chain -> {
            int original = (Integer) chain.proceed();
            Object app = chain.getThisObject();
            if (!record.isInstance(app)) return original;
            String pkg = processPackage(info, app);
            if (pkg == null || !enhancedApps.contains(pkg)) return original;
            return Math.min(original, 500);
        });
        module.log(Log.INFO, TAG, "Priority hook ready");
    }

    private void installWhitelist(ClassLoader loader) throws ReflectiveOperationException {
        Class<?> record = Class.forName("com.android.server.am.ProcessRecord", false, loader);
        Class<?> manager = Class.forName("com.android.server.am.ProcessManagerService", false, loader);
        Field info = field(record, "info");
        module.hook(method(manager, "isInWhiteList", record, int.class, int.class)).intercept(chain -> {
            String pkg = processPackage(info, chain.getArg(0));
            int policy = (Integer) chain.getArg(2);
            if (pkg != null && enhancedApps.contains(pkg) &&
                    (policy == 1 || policy == 7 || BACKGROUND_POLICIES.contains(policy))) {
                return true;
            }
            return chain.proceed();
        });
        module.log(Log.INFO, TAG, "HyperOS cleanup whitelist ready");
    }

    private void installAndroidFreezer(ClassLoader loader) throws ReflectiveOperationException {
        Class<?> record = Class.forName("com.android.server.am.ProcessRecord", false, loader);
        Class<?> freezer = Class.forName("com.android.server.am.CachedAppOptimizer", false, loader);
        Field info = field(record, "info");
        module.hook(method(freezer, "freezeAppAsyncInternalLSP", record, long.class, boolean.class)).intercept(chain -> {
            String pkg = processPackage(info, chain.getArg(0));
            if (pkg != null && enhancedApps.contains(pkg) && !((Boolean) chain.getArg(2))) {
                return null;
            }
            return chain.proceed();
        });
        module.log(Log.INFO, TAG, "Android freezer hook ready");
    }

    private void installMiuiFreezer(ClassLoader loader) throws ReflectiveOperationException {
        Class<?> freezer = Class.forName("com.miui.server.greeze.GreezeManagerService", false, loader);
        Method packageForUid = method(freezer, "getPackageNameFromUid", int.class);
        // This flag is used by the vendor freezer to exempt push-sensitive apps.
        module.hook(method(freezer, "isMipushProtectApp", int.class)).intercept(chain -> {
            Object original = chain.proceed();
            if (Boolean.TRUE.equals(original)) return original;
            try {
                String pkg = (String) packageForUid.invoke(chain.getThisObject(), chain.getArg(0));
                if (pkg != null && !only.contains(pkg) && enhancedApps.contains(pkg)) return true;
            } catch (ReflectiveOperationException | RuntimeException ignored) {}
            return original;
        });
        module.log(Log.INFO, TAG, "HyperOS push-sensitive freezer whitelist ready");
    }

    private void installSceneCleaner(ClassLoader loader) throws ReflectiveOperationException {
        Class<?> scene = Class.forName("com.android.server.am.ProcessSceneCleaner", false, loader);
        Class<?> cleaner = Class.forName("com.android.server.am.ProcessCleanerBase", false, loader);
        Class<?> config = Class.forName("miui.process.ProcessConfig", false, loader);
        Class<?> policy = Class.forName("com.android.server.am.ProcessPolicy", false, loader);
        Method getPackage = method(config, "getKillingPackage");
        Method getPolicy = method(config, "getPolicy");
        Method taskId = method(config,"getTaskId");
        module.hook(method(scene, "handleSwipeKill", config)).intercept(chain -> {
            try {
                Object request = chain.getArg(0);
                String pkg = (String) getPackage.invoke(request);
                if (pkg != null && protectedApps.contains(pkg) &&
                        (!only.contains(pkg) || mainTaskId(chain.getThisObject(),(Integer)taskId.invoke(request)))) {
                    module.log(Log.INFO, TAG, "Blocked HyperOS swipe before task removal " + pkg);
                    return true;
                }
            } catch (ReflectiveOperationException | RuntimeException ignored) {}
            return chain.proceed();
        });
        module.hook(method(cleaner, "getProcessPolicyWhiteList", config, policy)).intercept(chain -> {
            Object result = chain.proceed();
            try {
                if (!protectedApps.isEmpty() && (Integer) getPolicy.invoke(chain.getArg(0)) == 1 && result instanceof List<?>) {
                    ArrayList<Object> whitelist = new ArrayList<>((List<?>) result);
                    for (String pkg : protectedApps) if (!only.contains(pkg) && !whitelist.contains(pkg)) whitelist.add(pkg);
                    return whitelist;
                }
            } catch (ReflectiveOperationException | RuntimeException ignored) {}
            return result;
        });
        // A package whitelist would also exempt every mini-program. Keep only main task IDs.
        module.hook(method(cleaner,"removeTasksIfNeeded",List.class,Set.class,List.class,List.class,policy))
            .intercept(chain -> {
                if (Collections.disjoint(protectedApps,only) || !(chain.getArg(0) instanceof List<?> ids)) return chain.proceed();
                ArrayList<Object> filtered=new ArrayList<>(ids);
                filtered.removeIf(id -> id instanceof Integer n && mainTaskId(chain.getThisObject(),n));
                if(filtered.size()==ids.size())return chain.proceed();
                Object[] args=chain.getArgs().toArray();
                args[0]=filtered;
                return chain.proceed(args);
            });
        module.log(Log.INFO, TAG, "HyperOS scene cleaner task hooks ready");
    }

    private boolean mainTaskId(Object cleaner,int id){
        if(id<0)return false;
        try{
            Object am=field(cleaner.getClass(),"mAMS").get(cleaner);
            Object atm=field(am.getClass(),"mActivityTaskManager").get(am);
            Object lock=field(atm.getClass(),"mGlobalLock").get(atm);
            synchronized(lock){
                Object root=field(atm.getClass(),"mRootWindowContainer").get(atm);
                Object task=method(root.getClass(),"anyTaskForId",int.class,int.class).invoke(root,id,1);
                if(task==null)return false;
                String pkg=taskPackage(task,field(task.getClass(),"realActivity"),field(task.getClass(),"intent"));
                return pkg!=null && only.contains(pkg) && protectedApps.contains(pkg);
            }
        }catch(ReflectiveOperationException | RuntimeException ignored){return false;}
    }

    private static boolean isLauncher(Context context) {
        int uid = Binder.getCallingUid();
        long identity = Binder.clearCallingIdentity();
        try {
            String[] packages = context.getPackageManager().getPackagesForUid(uid);
            if (packages == null) return false;
            for (String pkg : packages) {
                if (pkg.equals("com.miui.home") || pkg.equals("com.android.systemui")) return true;
            }
            return false;
        } finally { Binder.restoreCallingIdentity(identity); }
    }

    private String taskPackage(Object task, Field component, Field intent) {
        if (task == null) return null;
        try {
            ComponentName name = (ComponentName) component.get(task);
            if (name == null) {
                Intent base = (Intent) intent.get(task);
                name = base == null ? null : base.getComponent();
            }
            if(name==null)return null;
            String pkg=name.getPackageName();
            if(!only.contains(pkg))return pkg;
            Intent launch=(Intent)intent.get(task);
            boolean launcher=launch!=null && Intent.ACTION_MAIN.equals(launch.getAction()) && launch.hasCategory(Intent.CATEGORY_LAUNCHER);
            android.os.Bundle snapshot=roots;
            return matchesRoot(pkg,name.getClassName(),snapshot==null?null:snapshot.getString(pkg),launcher)?pkg:null;
        } catch (ReflectiveOperationException | RuntimeException e) { return null; }
    }

    private String processPackage(Field info, Object process) {
        if (process == null) return null;
        try {
            ApplicationInfo app = (ApplicationInfo) info.get(process);
            if(app==null || !only.contains(app.packageName))return app==null?null:app.packageName;
            // ApplicationInfo.processName is shared across child processes. Use the actual record.
            Field f=processName;
            if(f==null)processName=f=field(process.getClass(),"processName");
            return matchesProcess(app.packageName,(String)f.get(process),app.processName)?app.packageName:null;
        } catch (ReflectiveOperationException | RuntimeException e) { return null; }
    }

    private static Field field(Class<?> type, String name) throws NoSuchFieldException {
        for (Class<?> c = type; c != null; c = c.getSuperclass()) {
            try { Field f = c.getDeclaredField(name); f.setAccessible(true); return f; }
            catch (NoSuchFieldException ignored) {}
        }
        throw new NoSuchFieldException(name);
    }
    private static Method method(Class<?> type, String name, Class<?>... params) throws NoSuchMethodException {
        for (Class<?> c = type; c != null; c = c.getSuperclass()) {
            try { Method m = c.getDeclaredMethod(name, params); m.setAccessible(true); return m; }
            catch (NoSuchMethodException ignored) {}
        }
        throw new NoSuchMethodException(name);
    }
}
