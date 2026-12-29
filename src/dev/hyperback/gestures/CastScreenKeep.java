package dev.hyperback.gestures;

import android.content.Context;
import android.hardware.display.DisplayManager;
import android.media.projection.MediaProjectionManager;
import android.os.Handler;
import android.os.HandlerThread;
import android.os.PowerManager;
import android.util.Log;
import android.view.Display;



import java.lang.reflect.Method;
import java.util.Set;

// Adapted from CastScreenKeep 1.1. HyperBack supplies the system context and live preference.
final class CastScreenKeep {
    static final String ENABLED = "cast_screen_keep";
    private final Runnable tick = this::update;
    private volatile boolean enabled;

    private static final String TAG = "CastScreenKeep";
    private static final Set<String> CAST_OWNERS = Set.of(
        "com.milink.service", "com.xiaomi.mirror", "com.miui.screenproject",
        "com.xiaomi.screenproject", "com.xiaomi.miplay_client"
    );
    private static final int TYPE_WIFI = 3;
    private static final int TYPE_VIRTUAL = 5;
    private boolean started;
    private Method displayType, displayOwner, wifiStatus, wifiState, activeProjection, projectionOwner;
    private DisplayManager displays;
    private MediaProjectionManager projections;
    private PowerManager power;
    private PowerManager.WakeLock screenLock;
    private Handler handler;
    private boolean casting;
    private volatile boolean protecting;

    // Called serially on the HyperBack configuration worker.
    void configure(Context context, boolean on) {
        if (on == enabled) return;
        try {
            if (on && !started) start(context);
            if (!started) return;
            enabled = on;
            handler.post(() -> {
                handler.removeCallbacks(tick);
                update();
            });
        } catch (ReflectiveOperationException | RuntimeException | LinkageError e) {
            Log.w(TAG, "Could not configure cast monitoring", e);
        }
    }

    void install(Module module, ClassLoader loader) {
        try {
            Class<?> vendor = Class.forName("com.android.server.power.PowerManagerServiceImpl", false, loader);
            Method adjust = vendor.getDeclaredMethod("adjustWakeLockDueToHangUpLocked", int.class);
            module.hook(adjust).intercept(chain -> {
                int original = (Integer) chain.proceed();
                int requested = (Integer) chain.getArg(0);
                // HyperOS strips SCREEN_BRIGHT, SCREEN_DIM and STAY_AWAKE while casting.
                // Restore only the existing screen-lock bits while this module is protecting a cast.
                return enabled && protecting ? original | (requested & 38) : original;
            });
            Log.i(TAG, "Installed HyperOS casting wake-lock fix");
        } catch (ReflectiveOperationException | RuntimeException | LinkageError error) {
            Log.w(TAG, "HyperOS casting wake-lock fix unavailable", error);
        }
    }

    private void start(Context context) throws ReflectiveOperationException {
        displays = context.getSystemService(DisplayManager.class);
        power = context.getSystemService(PowerManager.class);
        projections = context.getSystemService(MediaProjectionManager.class);
        if (displays == null || power == null) return;
        displayType = Display.class.getMethod("getType");
        displayOwner = Display.class.getMethod("getOwnerPackageName");
        try {
            wifiStatus = DisplayManager.class.getMethod("getWifiDisplayStatus");
            wifiState = wifiStatus.getReturnType().getMethod("getActiveDisplayState");
        } catch (ReflectiveOperationException ignored) {
            wifiStatus = null;
        }
        if (projections != null) {
            try {
                activeProjection = MediaProjectionManager.class.getMethod("getActiveProjectionInfo");
                projectionOwner = activeProjection.getReturnType().getMethod("getPackageName");
            } catch (ReflectiveOperationException ignored) {
                activeProjection = null;
            }
        }
        screenLock = power.newWakeLock(PowerManager.SCREEN_BRIGHT_WAKE_LOCK, TAG + ":casting");
        screenLock.setReferenceCounted(false);
        HandlerThread thread = new HandlerThread(TAG);
        thread.start();
        handler = new Handler(thread.getLooper());
        started = true;

        Log.i(TAG, "Cast monitoring started");
    }

    private boolean isCasting() throws ReflectiveOperationException {
        for (Display display : displays.getDisplays()) {
            if (display.getDisplayId() == Display.DEFAULT_DISPLAY || !display.isValid() ||
                    display.getState() == Display.STATE_OFF) continue;
            int type = (Integer) displayType.invoke(display);
            if (type == TYPE_WIFI) return true;
            if (type == TYPE_VIRTUAL) {
                String owner = (String) displayOwner.invoke(display);
                if (owner != null && CAST_OWNERS.contains(owner)) return true;
            }
        }
        if (wifiStatus != null) {
            Object status = wifiStatus.invoke(displays);
            if (status != null && (Integer) wifiState.invoke(status) == 2) return true;
        }
        if (activeProjection != null) {
            Object info = activeProjection.invoke(projections);
            if (info != null) {
                String owner = (String) projectionOwner.invoke(info);
                return owner != null && CAST_OWNERS.contains(owner);
            }
        }
        return false;
    }

    private void update() {
        try {
            boolean active = enabled && isCasting();
            if (active != casting) {
                casting = active;
                Log.i(TAG, active ? "Cast started" : "Cast ended");
            }
            if (active && power.isInteractive()) {
                // A bounded lease expires automatically if the monitor stops.
                protecting = true;
                screenLock.acquire(12000);
            } else {
                protecting = false;
                if (screenLock.isHeld()) screenLock.release();
            }
        } catch (ReflectiveOperationException | RuntimeException | LinkageError error) {
            protecting = false;
            if (screenLock.isHeld()) screenLock.release();
            Log.w(TAG, "Cast state query failed", error);
            if (enabled) handler.postDelayed(tick, 12000);
            return;
        }
        if (enabled) handler.postDelayed(tick, casting ? 3000 : 2000);
    }
}
