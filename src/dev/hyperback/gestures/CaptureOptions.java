package dev.hyperback.gestures;

import android.content.SharedPreferences;
import java.lang.reflect.Field;

/** Opt-in, one-shot screenshots only. Leave projection, recording and capture notifications alone. */
final class CaptureOptions {
    static void install(Module module,ClassLoader loader,SharedPreferences prefs) {
        if (prefs.getBoolean("shot_fast",false)) {
            for (String owner:new String[]{"com.android.server.input.KeyGestureController","com.android.server.policy.PhoneWindowManager"}) {
                try {
                    boolean found=false;
                    for (var method : Firmware.type(owner,loader).getDeclaredMethods())
                        if (method.getName().equals("getScreenshotChordLongPressDelay") && (method.getReturnType()==long.class || method.getReturnType()==int.class)) {
                            if(method.getReturnType()==long.class)module.hook(method).intercept(chain -> 0L);
                            else module.hook(method).intercept(chain -> 0);
                            found=true;
                        }
                    Firmware.log("秒截图 "+owner+" 已匹配="+found);
                } catch (RuntimeException | LinkageError missing) { Firmware.log("秒截图未匹配 "+owner); }
            }
        }
        if (!prefs.getBoolean("shot_allow",false)) return;
        // Only enter this scope for the system's own display screenshot transaction.
        ThreadLocal<Boolean> screenshot=new ThreadLocal<>();
        Class<?> wm=Firmware.type("com.android.server.wm.WindowManagerService",loader);
        for (var m:wm.getDeclaredMethods()) {
            if (!m.getName().equals("captureDisplay")) continue;
            Firmware.log("截屏入口匹配 "+m.getName());
            module.hook(m).intercept(chain -> {
                if (Boolean.TRUE.equals(screenshot.get())) return chain.proceed();
                int uid=android.os.Binder.getCallingUid()%100000;
                if (uid!=android.os.Process.SYSTEM_UID) return chain.proceed();
                screenshot.set(true);
                try { return chain.proceed(); } finally { screenshot.remove(); }
            });
        }
        for (String name:new String[]{"android.window.ScreenCaptureInternal","android.window.ScreenCapture"}) {
            try {
                Class<?> type=Firmware.type(name,loader);
                Class<?> args=Firmware.type(name+"$CaptureArgs",loader);
                Field policy;
                try { policy=args.getDeclaredField("mSecureContentPolicy"); }
                catch (NoSuchFieldException absent) { policy=args.getDeclaredField("mCaptureSecureLayers"); }
                final Field field=policy;
                field.setAccessible(true);
                for (var m:type.getDeclaredMethods()) {
                    if (!m.getName().equals("nativeCaptureDisplay") && !m.getName().equals("nativeCaptureLayers")) continue;
                    if (m.getParameterCount()==0 || !args.isAssignableFrom(m.getParameterTypes()[0])) continue;
                    Firmware.log("截屏接口匹配 "+name+"."+m.getName());
                    module.hook(m).intercept(chain -> {
                        Object input=chain.getArg(0);
                        if (input==null || !Boolean.TRUE.equals(screenshot.get())) return chain.proceed();
                        Object old;
                        try {
                            old=field.get(input);
                            if (field.getType()==int.class) field.setInt(input,1);
                            else field.setBoolean(input,true);
                        } catch (IllegalAccessException | RuntimeException unsupported) { return chain.proceed(); }
                        try { return chain.proceed(); }
                        finally { try { field.set(input,old); } catch (IllegalAccessException ignored) {} }
                    });
                }
            } catch (ReflectiveOperationException | RuntimeException | LinkageError unavailable) {
                Firmware.log("截屏接口未匹配 "+name);
            }
        }
    }
}
