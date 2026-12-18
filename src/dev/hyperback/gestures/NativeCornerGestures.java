package dev.hyperback.gestures;

import android.app.Application;
import android.app.Instrumentation;
import android.app.KeyguardManager;
import android.content.Context;
import android.content.ComponentCallbacks;
import android.content.res.Configuration;
import android.database.ContentObserver;
import android.hardware.display.DisplayManager;
import android.util.DisplayMetrics;
import android.view.Display;
import android.view.View;
import android.os.Handler;
import android.os.Looper;
import android.view.InputDevice;
import android.view.InputEvent;
import android.view.MotionEvent;
import java.lang.reflect.Method;
import java.util.WeakHashMap;

final class NativeCornerGestures {
    static final String HOME = "com.miui.home", GLOBAL_HOME = "com.mi.android.globallauncher";
    static final String SYSTEM_UI = "com.android.systemui";

    static boolean isLauncher(Object pkg) { return HOME.equals(pkg) || GLOBAL_HOME.equals(pkg); }
    private static final String SYSTEM_BACK = "com.android.systemui.navigationbar.gestural.";
    private final Handler main = new Handler(Looper.getMainLooper());
    private final Method displayId = Firmware.optional(MotionEvent.class,"getDisplayId");
    private volatile Context context;
    private volatile Geometry geometry;
    private volatile Cuts cuts = new Cuts(0,0);

    private record Cuts(int back,int bottom) {}
    private record Geometry(int width,int height,float density) {}
    private record Stream(long downTime,int device) {
        boolean matches(MotionEvent event) {
            return downTime == event.getDownTime() && device == event.getDeviceId();
        }
    }

    static void install(Module module,ClassLoader loader,String pkg) {
        NativeCornerGestures gates = new NativeCornerGestures();
        boolean installed;
        if (isLauncher(pkg)) {
            installed = gates.hook(module,lookup(loader,"com.miui.home.recents.GestureStubView",
                    "onTouchEvent",MotionEvent.class),false);
            installed |= gates.hook(module,lookup(loader,"com.miui.home.recents.NavStubView",
                    "onTouchEvent",MotionEvent.class),true);
        } else {
            Method back = lookup(loader,SYSTEM_BACK+"DisplayBackGestureHandlerImpl$inputEventReceiver$1",
                    "onInputEvent",InputEvent.class);
            if (back == null) back = lookup(loader,SYSTEM_BACK+"EdgeBackGestureHandler",
                    "onMotionEvent",MotionEvent.class);
            if (back == null) back = lookup(loader,SYSTEM_BACK+"EdgeBackGestureHandler",
                    "onInputEvent",InputEvent.class);
            installed = gates.hook(module,back,false);
        }
        if (!installed) {
            Firmware.log("Corner gesture callbacks: no supported receiver in "+pkg);
            return;
        }
        module.hook(Firmware.method(Instrumentation.class,"callApplicationOnCreate",Application.class))
                .intercept(chain -> {
                    Application app = (Application)chain.getArg(0);
                    if (pkg.equals(app.getPackageName())) {
                        try { gates.attach(app); }
                        catch (RuntimeException error) { Firmware.log("Corner gesture settings unavailable: "+error); }
                    }
                    return chain.proceed();
                });
    }

    private static Method lookup(ClassLoader loader,String owner,String name,Class<?> argument) {
        try {
            // Only hook an implementation owned by this recognizer.
            Method method = Class.forName(owner,false,loader).getDeclaredMethod(name,argument);
            method.setAccessible(true);
            return method;
        } catch (ReflectiveOperationException | RuntimeException | LinkageError absent) { return null; }
    }

    private boolean hook(Module module,Method method,boolean bottom) {
        if (method == null) return false;
        Object handled = method.getReturnType() == boolean.class ? Boolean.TRUE : null;
        WeakHashMap<Object,Stream> blocked = new WeakHashMap<>();
        boolean[] loggedCut = {false};
        module.hook(method).intercept(chain -> {
            if (!(chain.getArg(0) instanceof MotionEvent event) || !event.isFromSource(InputDevice.SOURCE_TOUCHSCREEN))
                return chain.proceed();
            Object owner = chain.getThisObject();
            int action = event.getActionMasked();
            if (action == MotionEvent.ACTION_DOWN) {
                blocked.remove(owner);
                if (context == null) {
                    Context app = owner instanceof View view ? view.getContext() : null;
                    main.post(() -> attachIfAvailable(app));
                }
                if (shouldBlock(owner,event,bottom)) {
                    blocked.put(owner,new Stream(event.getDownTime(),event.getDeviceId()));
                    if (!loggedCut[0]) {
                        loggedCut[0] = true;
                        Firmware.log("Corner gesture: blocked first "+(bottom ? "bottom swipe" : "back swipe"));
                    }
                    return handled;
                }
            } else {
                Stream current = blocked.get(owner);
                if (current != null && current.matches(event)) {
                    if (action == MotionEvent.ACTION_UP || action == MotionEvent.ACTION_CANCEL) blocked.remove(owner);
                    return handled;
                }
            }
            return chain.proceed();
        });
        Firmware.log("Corner gesture range: "+method.getDeclaringClass().getSimpleName()+"."+method.getName());
        return true;
    }

    private boolean shouldBlock(Object owner,MotionEvent event,boolean bottom) {
        int length = bottom ? cuts.bottom : cuts.back;
        Context app = context;
        Geometry screen = geometry;
        if (length <= 0 || app == null || screen == null) return false;
        float cut = length*screen.density;
        boolean cropped = bottom ? CornerRanges.blocksBottom(event.getRawX(),screen.width,cut)
                : CornerRanges.blocksBack(event.getRawY(),screen.height,cut);
        if (!cropped) return false;
        try {
            int id = displayId == null ? -1 : ((Number)displayId.invoke(event)).intValue();
            if (id > 0) return false;
            if (id < 0 && owner instanceof View view) {
                Display display = view.getDisplay();
                if (display == null || display.getDisplayId() != Display.DEFAULT_DISPLAY) return false;
            } else if (id < 0) return false;
            return !app.getSystemService(KeyguardManager.class).isKeyguardLocked();
        } catch (ReflectiveOperationException | RuntimeException ignored) { return false; }
    }

    private void attachIfAvailable(Context candidate) {
        if (context != null) return;
        try {
            Context app = candidate == null ? (Context)Firmware.call(Firmware.type("android.app.ActivityThread",null),
                    "currentApplication") : candidate.getApplicationContext();
            if (app != null) attach(app);
        } catch (RuntimeException error) { Firmware.log("Corner gesture settings unavailable: "+error); }
    }

    private void attach(Context app) {
        if (context != null) return;
        context = app;
        app.getContentResolver().registerContentObserver(Config.URI,false,new ContentObserver(main) {
            @Override public void onChange(boolean selfChange) { refresh(); }
        });
        app.registerComponentCallbacks(new ComponentCallbacks() {
            @Override public void onConfigurationChanged(Configuration config) { refreshGeometry(); }
            @Override public void onLowMemory() {}
        });
        main.post(() -> { refreshGeometry(); refresh(); });
    }

    private void refreshGeometry() {
        try {
            var resources = context.getResources();
            if (resources.getConfiguration().orientation != Configuration.ORIENTATION_PORTRAIT) {
                geometry = null;
                return;
            }
            Display display = context.getSystemService(DisplayManager.class).getDisplay(Display.DEFAULT_DISPLAY);
            if (display == null) { geometry = null; return; }
            DisplayMetrics metrics = new DisplayMetrics();
            display.getRealMetrics(metrics);
            geometry = new Geometry(metrics.widthPixels,metrics.heightPixels,metrics.density);
        } catch (RuntimeException ignored) { geometry = null; }
    }

    private void refresh() {
        try {
            var state = context.getContentResolver().call(Config.URI,"native_corners",null,null);
            Cuts next = state == null ? new Cuts(0,0)
                    : new Cuts(state.getInt(CornerRanges.BACK),state.getInt(CornerRanges.BOTTOM));
            if (!next.equals(cuts)) Firmware.log("Corner gesture ranges loaded: "+next.back+"/"+next.bottom+" dp");
            cuts = next;
        } catch (RuntimeException ignored) { cuts = new Cuts(0,0); }
    }
}
