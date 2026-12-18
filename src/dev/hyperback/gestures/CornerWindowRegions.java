package dev.hyperback.gestures;

import android.graphics.Rect;
import android.graphics.Region;
import android.view.WindowManager;

/** Restrict only Xiaomi's three gesture windows before WindowManager publishes their input regions. */
final class CornerWindowRegions {
    private record Areas(int width,int height,int back,int bottom) {}
    private volatile Areas areas = new Areas(0,0,0,0);
    private volatile Object windowManager;
    private int reported;

    void install(Module module,ClassLoader loader) {
        Class<?> state = Firmware.type("com.android.server.wm.WindowState",loader);
        var method = Firmware.optional(state,"getSurfaceTouchableRegion",Region.class,WindowManager.LayoutParams.class);
        if (method == null || Firmware.optional(state,"getFrame") == null
                || Firmware.optional(state,"getOwningPackage") == null
                || Firmware.optional(state,"getDisplayId") == null) {
            Firmware.log("Corner window regions: firmware methods unavailable");
            return;
        }
        module.hook(method).intercept(chain -> {
            Object result = chain.proceed();
            Areas current = areas;
            if (current.back == 0 && current.bottom == 0) return result;
            WindowManager.LayoutParams attrs = (WindowManager.LayoutParams)chain.getArg(1);
            int kind = switch (String.valueOf(attrs.getTitle())) {
                case "GestureStubLeft" -> 1;
                case "GestureStubRight" -> 2;
                case "GestureStubHome" -> 4;
                default -> 0;
            };
            if (kind == 0 || (kind == 4 ? current.bottom : current.back) == 0) return result;
            Object window = chain.getThisObject();
            Region region = (Region)chain.getArg(0);
            try {
                if (!Integer.valueOf(0).equals(Firmware.call(window,"getDisplayId"))) return result;
                Object owner = Firmware.call(window,"getOwningPackage");
                if (!NativeCornerGestures.HOME.equals(owner) && !NativeCornerGestures.GLOBAL_HOME.equals(owner)) return result;
                Rect frame = (Rect)Firmware.call(window,"getFrame");
                if (frame.isEmpty() || region.isEmpty()) return result;
                region.op(retainedRegion(frame,current,kind == 4),Region.Op.INTERSECT);
                if ((reported & kind) == 0) {
                    reported |= kind;
                    // WMS holds its layout lock here; don't query the logging provider on that thread.
                    android.util.Log.i("HyperBack","Corner gesture window clipped: "+attrs.getTitle());
                }
            } catch (RuntimeException ignored) {}
            return result;
        });
        Firmware.log("Corner window regions: window input hook installed");
    }

    private static Rect retainedRegion(Rect frame,Areas current,boolean bottom) {
        if (bottom) {
            int edge = CornerRanges.bottomMargin(current.width,current.bottom);
            return new Rect(edge-frame.left,0,current.width-edge-frame.left,frame.height());
        }
        int edge = CornerRanges.backMargin(current.height,current.back);
        return new Rect(0,0,frame.width(),Math.max(0,current.height-edge-frame.top));
    }

    void attachWindowManager(Object manager) { windowManager = manager; }

    void configure(int width,int height,float density,int back,int bottom) {
        Areas next = new Areas(width,height,Math.round(back*density),Math.round(bottom*density));
        Areas previous = areas;
        if (next.equals(previous)) return;
        areas = next;
        if ((previous.back | previous.bottom | next.back | next.bottom) == 0) return;
        Object manager = windowManager;
        if (manager == null) return;
        try {
            synchronized (Firmware.field(manager,"mGlobalLock")) {
                Object display = Firmware.call(manager,"getDefaultDisplayContentLocked");
                Object monitor = Firmware.call(display,"getInputMonitor");
                Firmware.call(monitor,"updateInputWindowsLw",new Class<?>[]{boolean.class},true);
            }
        } catch (RuntimeException ex) {
            Firmware.log("Corner window regions: refresh deferred to next natural relayout ("+ex.getMessage()+")");
        }
    }
}
