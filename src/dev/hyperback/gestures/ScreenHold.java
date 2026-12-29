package dev.hyperback.gestures;

import android.app.ActivityManager;
import android.app.KeyguardManager;
import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.Intent;
import android.content.IntentFilter;
import android.database.ContentObserver;
import android.hardware.display.DisplayManager;
import android.os.Build;
import android.os.Handler;
import android.os.IBinder;
import android.os.PowerManager;
import android.os.SystemClock;
import android.view.Display;
import android.view.InputDevice;
import android.view.View;
import android.view.WindowManager;
import android.graphics.Color;
import android.graphics.PixelFormat;
import android.view.KeyEvent;
import android.view.MotionEvent;
import android.view.ViewConfiguration;

/** Owns a temporary main-panel blanking session in system_server. */
final class ScreenHold {
    static final String ACTION = "dev.hyperback.gestures.SCREEN_HOLD";
    static final String DOUBLE_TAP = "screen_hold_double_tap";
    static final int UNAVAILABLE = -1, OFF = 0, ON = 1;
    private static final long KEYGUARD_FALLBACK_INTERVAL = 30_000L;
    private final Class<?> displayControl;
    private final Class<?> surfaceControl;
    private Context context;
    private Handler worker;
    private PowerManager power;
    private KeyguardManager keyguard;
    private PowerManager.WakeLock keepAwake;
    private boolean observingKeyguard;
    private IBinder panel;
    private WindowManager blackoutManager;
    private View blackout;
    private volatile boolean physicalBlank;
    private volatile boolean enabled;
    private volatile boolean dark;
    private volatile boolean doubleTap = true;
    private volatile long darkSince;
    private long trackedSession, firstTap = -1, tapDown = -1;
    private float downX, downY, firstX, firstY, touchSlopSquared, doubleSlopSquared;
    private int recoveryMinutes;
    private long powerDown = -1;
    private final Runnable expire = () -> stop(true);
    private final Runnable checkKeyguardFallback = this::checkKeyguardFallback;
    private final KeyguardManager.KeyguardLockedStateListener lockChanged = locked -> {
        if (locked) endForSystemState();
    };

    private ScreenHold(ClassLoader loader) {
        displayControl = Firmware.type("com.android.server.display.DisplayControl", loader);
        surfaceControl = Firmware.type("android.view.SurfaceControl", loader);
        Firmware.method(surfaceControl, "setDisplayPowerMode", IBinder.class, int.class);
        Firmware.method(displayControl, "getPhysicalDisplayToken", long.class);
        Firmware.method(Display.class, "getAddress");
    }

    static ScreenHold install(Module module, ClassLoader loader) {
        if (Build.VERSION.SDK_INT < 34) return null;
        try {
            ScreenHold hold = new ScreenHold(loader);
            Class<?> policy;
            try { policy = Firmware.type("com.android.server.policy.MiuiPhoneWindowManager", loader); }
            catch (RuntimeException | LinkageError missing) { policy = Firmware.type("com.android.server.policy.PhoneWindowManager", loader); }
            module.hook(Firmware.method(policy, "interceptKeyBeforeQueueing", KeyEvent.class, int.class))
                    .intercept(chain -> hold.handlePower((KeyEvent) chain.getArg(0)) ? 0 : chain.proceed());
            return hold;
        } catch (RuntimeException | LinkageError error) {
            Firmware.log("ScreenHold unavailable: " + error);
            return null;
        }
    }

    void register(Context host, Handler handler) {
        context = host;
        worker = handler;
        power = host.getSystemService(PowerManager.class);
        keyguard = host.getSystemService(KeyguardManager.class);
        var touch = ViewConfiguration.get(host);
        touchSlopSquared = (float)touch.getScaledTouchSlop() * touch.getScaledTouchSlop();
        doubleSlopSquared = (float)touch.getScaledDoubleTapSlop() * touch.getScaledDoubleTapSlop();
        host.registerReceiver(new BroadcastReceiver() {
            @Override public void onReceive(Context host, Intent command) {
                setResultCode(UNAVAILABLE);
                if (!owner()) return;
                boolean explicit = command.hasExtra("enabled");
                boolean requested = explicit ? command.getBooleanExtra("enabled",false) : !enabled;
                if ((explicit || command.getBooleanExtra("toggle",false)) && requested != enabled) {
                    if (enabled) {
                        enabled = false;
                        if (!stop(true)) return;
                    } else {
                        if (!allowed()) return;
                        enabled = true;
                    }
                    Firmware.log("ScreenHold: power key mode enabled=" + enabled);
                }
                setResultCode(enabled ? ON : OFF);
            }
        }, new IntentFilter(ACTION), DeveloperSwitch.PERMISSION, handler, Context.RECEIVER_EXPORTED);
        IntentFilter events = new IntentFilter(Intent.ACTION_SCREEN_OFF);
        events.addAction("android.intent.action.USER_SWITCHED");
        host.registerReceiver(new BroadcastReceiver() {
            @Override public void onReceive(Context host, Intent event) {
                boolean screenOff = Intent.ACTION_SCREEN_OFF.equals(event.getAction());
                if (!screenOff) enabled = false;
                if (!screenOff || !power.isInteractive()) stop(!screenOff);
            }
        }, events, null, handler);
        host.getContentResolver().registerContentObserver(Config.URI, false, new ContentObserver(handler) {
            @Override public void onChange(boolean selfChange) {
                if (!enabled) return;
                if (!allowed()) {
                    enabled = false;
                    stop(true);
                } else if (dark) {
                    scheduleRecovery();
                }
            }
        });
    }

    boolean needsInputFilter() { return dark && physicalBlank; }

    synchronized boolean consumeDarkTouch(MotionEvent motion) {
        if (!dark) return false;
        if (!doubleTap || motion.getDeviceId() < 0) return true;
        long session = darkSince;
        if (trackedSession != session) {
            trackedSession = session;
            firstTap = tapDown = -1;
        }
        long time = motion.getEventTime();
        float x = motion.getX(), y = motion.getY();
        switch (motion.getActionMasked()) {
            case MotionEvent.ACTION_DOWN -> { tapDown = time; downX = x; downY = y; }
            case MotionEvent.ACTION_MOVE -> {
                if (distance(x,y,downX,downY) > touchSlopSquared) firstTap = tapDown = -1;
            }
            case MotionEvent.ACTION_CANCEL, MotionEvent.ACTION_POINTER_DOWN -> firstTap = tapDown = -1;
            case MotionEvent.ACTION_UP -> {
                if (tapDown < 0 || time - tapDown > 230 || distance(x,y,downX,downY) > touchSlopSquared) {
                    firstTap = tapDown = -1;
                    return true;
                }
                long gap = tapDown - firstTap;
                if (firstTap >= 0 && gap >= 35 && gap <= ViewConfiguration.getDoubleTapTimeout()
                        && distance(x,y,firstX,firstY) <= doubleSlopSquared) {
                    firstTap = -1;
                    worker.post(() -> {
                        if (dark && doubleTap && darkSince == session && enabled
                                && power.isInteractive() && !keyguard.isKeyguardLocked()) stop(true);
                    });
                } else {
                    firstTap = time;
                    firstX = x;
                    firstY = y;
                }
                tapDown = -1;
            }
        }
        return true;
    }

    private static float distance(float x,float y,float fromX,float fromY) {
        float dx = x-fromX, dy = y-fromY;
        return dx*dx + dy*dy;
    }

    private boolean handlePower(KeyEvent key) {
        if (key.getKeyCode() != KeyEvent.KEYCODE_POWER || key.getDeviceId() < 0) return false;
        if (key.getAction() == KeyEvent.ACTION_UP && powerDown == key.getDownTime()) {
            powerDown = -1;
            if (!key.isCanceled()) worker.post(this::togglePanel);
            return true;
        }
        if (key.getAction() != KeyEvent.ACTION_DOWN) return false;
        if (powerDown == key.getDownTime()) return true;
        if (!enabled || key.getRepeatCount() != 0 || !power.isInteractive()
                || keyguard.isKeyguardLocked()) return false;
        powerDown = key.getDownTime();
        return true;
    }

    private void togglePanel() {
        if (!enabled) return;
        if (dark) {
            if (stop(true)) Firmware.log("ScreenHold: power key restored panel");
        } else {
            start();
        }
    }

    private boolean start() {
        if (!allowed() || !power.isInteractive()
                || keyguard.isDeviceLocked() || keyguard.isKeyguardLocked()) return false;
        try {
            Display display = context.getSystemService(DisplayManager.class).getDisplay(Display.DEFAULT_DISPLAY);
            if (display == null || display.getState() != Display.STATE_ON) return false;
            Object address = Firmware.call(display, "getAddress");
            if (address == null) return false;
            long physicalId = (long) Firmware.call(address, "getPhysicalDisplayId");
            panel = (IBinder) Firmware.call(displayControl, "getPhysicalDisplayToken",
                    new Class<?>[]{long.class}, physicalId);
            if (panel == null) return false;
            keepAwake = power.newWakeLock(PowerManager.SCREEN_BRIGHT_WAKE_LOCK, "HyperBack:ScreenHold");
            keepAwake.setReferenceCounted(false);
            keepAwake.acquire();
            noteActivity();
            darkSince = SystemClock.uptimeMillis();
            dark = true;
            if (!doubleTap || !showBlackout(display)) {
                physicalBlank = true;
                panelPower(0);
            }
            observeKeyguard();
            if (endForSystemState()) return false;
            scheduleRecovery();
            Firmware.log("ScreenHold: panel off, system interactive=" + power.isInteractive());
            return true;
        } catch (RuntimeException | LinkageError error) {
            stop(true);
            Firmware.log("ScreenHold start: " + error);
            return false;
        }
    }

    private boolean showBlackout(Display display) {
        try {
            Context displayContext = context.createDisplayContext(display)
                    .createWindowContext(WindowManager.LayoutParams.TYPE_SYSTEM_ERROR,null);
            WindowManager manager = displayContext.getSystemService(WindowManager.class);
            View cover = new View(displayContext) {
                @Override public boolean onTouchEvent(MotionEvent event) {
                    if (event.isFromSource(InputDevice.SOURCE_TOUCHSCREEN)) consumeDarkTouch(event);
                    return true;
                }
            };
            cover.setBackgroundColor(Color.BLACK);
            cover.setImportantForAccessibility(View.IMPORTANT_FOR_ACCESSIBILITY_NO_HIDE_DESCENDANTS);
            WindowManager.LayoutParams layout = new WindowManager.LayoutParams(
                    WindowManager.LayoutParams.MATCH_PARENT,WindowManager.LayoutParams.MATCH_PARENT,
                    WindowManager.LayoutParams.TYPE_SYSTEM_ERROR,
                    WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE | WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN
                            | WindowManager.LayoutParams.FLAG_SECURE,
                    PixelFormat.OPAQUE);
            layout.setFitInsetsTypes(0);
            layout.layoutInDisplayCutoutMode = WindowManager.LayoutParams.LAYOUT_IN_DISPLAY_CUTOUT_MODE_ALWAYS;
            layout.setTitle("HyperBack ScreenHold");
            manager.addView(cover,layout);
            blackoutManager = manager;
            blackout = cover;
            return true;
        } catch (RuntimeException | LinkageError error) {
            Firmware.log("ScreenHold: touch blackout unavailable: "+error);
            return false;
        }
    }

    private void scheduleRecovery() {
        worker.removeCallbacks(expire);
        if (recoveryMinutes > 0) worker.postAtTime(expire, darkSince + recoveryMinutes * 60_000L);
    }

    private boolean stop(boolean restorePanel) {
        if (panel == null && blackout == null) return true;
        boolean restored = true;
        try {
            if (blackout != null) blackoutManager.removeViewImmediate(blackout);
            if (restorePanel && power.isInteractive()) {
                if (physicalBlank) panelPower(2);
                if (!keyguard.isKeyguardLocked()) noteActivity();
            }
        } catch (RuntimeException | LinkageError error) {
            restored = false;
            Firmware.log("ScreenHold restore: " + error);
        } finally {
            dark = false;
            physicalBlank = false;
            blackout = null;
            blackoutManager = null;
            panel = null;
            worker.removeCallbacks(expire);
            stopObservingKeyguard();
            if (keepAwake != null && keepAwake.isHeld()) keepAwake.release();
            keepAwake = null;
        }
        return restored;
    }

    private void observeKeyguard() {
        try {
            keyguard.addKeyguardLockedStateListener(worker::post,lockChanged);
            observingKeyguard = true;
        } catch (RuntimeException | LinkageError unavailable) {
            // Older framework variants lack the callback. The screen wake lock still owns inactivity.
            worker.postDelayed(checkKeyguardFallback,KEYGUARD_FALLBACK_INTERVAL);
            Firmware.log("ScreenHold: keyguard listener unavailable: "+unavailable);
        }
    }

    private void stopObservingKeyguard() {
        worker.removeCallbacks(checkKeyguardFallback);
        if (!observingKeyguard) return;
        observingKeyguard = false;
        try { keyguard.removeKeyguardLockedStateListener(lockChanged); }
        catch (RuntimeException | LinkageError unavailable) {
            Firmware.log("ScreenHold: keyguard listener cleanup: "+unavailable);
        }
    }

    private boolean endForSystemState() {
        if (!dark) return false;
        boolean interactive = power.isInteractive();
        if (interactive && !keyguard.isKeyguardLocked()) return false;
        stop(interactive);
        Firmware.log("ScreenHold: system sleep or lock ended the session");
        return true;
    }

    private void checkKeyguardFallback() {
        if (dark && !endForSystemState()) {
            worker.postDelayed(checkKeyguardFallback,KEYGUARD_FALLBACK_INTERVAL);
        }
    }

    private void noteActivity() {
        try {
            Firmware.call(power, "userActivity", new Class<?>[]{long.class, int.class, int.class},
                    SystemClock.uptimeMillis(), 0, 0);
        } catch (RuntimeException | LinkageError error) {
            android.util.Log.w("HyperBack", "ScreenHold: userActivity unavailable", error);
        }
    }

    private void panelPower(int mode) {
        Firmware.call(surfaceControl, "setDisplayPowerMode", new Class<?>[]{IBinder.class, int.class}, panel, mode);
    }

    private static boolean owner() {
        return Integer.valueOf(0).equals(Firmware.call(ActivityManager.class, "getCurrentUser"));
    }

    private boolean allowed() {
        try {
            var features = context.getContentResolver().call(Config.URI, "features", null, null);
            if (features != null) {
                recoveryMinutes = features.getInt(Config.SCREEN_HOLD_MINUTES);
                doubleTap = features.getBoolean(DOUBLE_TAP,true);
            }
            return owner() && features != null && !features.getBoolean("safe");
        } catch (RuntimeException | LinkageError error) {
            return false;
        }
    }
}
