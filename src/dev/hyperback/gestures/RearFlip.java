package dev.hyperback.gestures;

import android.app.AlarmManager;
import android.app.Application;
import android.app.NotificationManager;
import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.Intent;
import android.content.IntentFilter;
import android.content.SharedPreferences;
import android.database.ContentObserver;
import android.hardware.Sensor;
import android.hardware.SensorEvent;
import android.hardware.SensorEventListener;
import android.hardware.SensorManager;
import android.hardware.display.DisplayManager;
import android.os.Handler;
import android.os.Looper;
import android.os.PowerManager;
import android.os.SystemClock;
import android.provider.Settings;
import android.view.Display;
import android.view.MotionEvent;
import java.lang.reflect.Method;
import java.time.ZonedDateTime;

/** Manages the native rear ambient setting and the independent rear flip gesture. */
final class RearFlip implements SensorEventListener {
    static final String PACKAGE = "com.xiaomi.subscreencenter";
    static final String LOCK_WALLPAPER = "rear_lock_wallpaper";
    private static final int REAR_DISPLAY = 1; // Display used by Xiaomi SubScreenCenterApp.
    private static final int UPSIDE_DOWN_SENSOR = 33171024;
    private static final long GRAVITY_SETTLE_MS = 700;
    private static final int GRAVITY_SAMPLE_US = 80_000;
    private static final int NO_DOZE = 1;
    private static final int UNKNOWN = -1, HELD = 0, FACE_DOWN = 1;
    // PowerManagerServiceImpl.updateRearDozeSettings observes this setting for display 1.
    private static final String REAR_AOD = "rear_doze_always_on";

    private final Handler main = new Handler(Looper.getMainLooper());
    private final Method wake, sleep, getDisplayType;
    private Application app;
    private SharedPreferences policy;
    private SensorManager sensors;
    private DisplayManager displays;
    private Sensor postureSensor, gravitySensor;
    private PowerManager.WakeLock transition;
    private long lastGravity;
    private int lastVendorPose = UNKNOWN;
    private boolean gravityListening, frontScreenOn;
    private AlarmManager alarms;
    private boolean wantSmart, wantFlip, quickActive, flipArmed;
    private boolean flipBackOff, ownsQuickWake, quickWasOn;
    private boolean smartActive;
    private int rule, startMinute, endMinute;
    private long lastQuickWake;
    private final AlarmManager.OnAlarmListener ruleAlarm = this::applyRule;
    private boolean enabled;
    private int policyRetries;
    private int retries, candidate = UNKNOWN;
    private int displayRetries;
    private int pose = UNKNOWN;
    private final Runnable retryAmbientSetting = this::applyAmbientSetting;
    private final Runnable stopGravityAfterSettle = () -> {
        if (lastVendorPose != UNKNOWN && !(quickActive && frontScreenOn)) stopGravity();
        else if (enabled && gravityListening && lastVendorPose != UNKNOWN && gravitySensor != null)
            sampleRate(160_000);
    };
    private final Runnable commitPose = () -> {
        if (pose == candidate) return;
        pose = candidate;
        if (smartActive) applySmartPose();
        if (quickActive && pose == HELD && flipArmed) quickSleep();
    };
    private final DisplayManager.DisplayListener rearDisplayListener = new DisplayManager.DisplayListener() {
        @Override public void onDisplayAdded(int id) {}
        @Override public void onDisplayRemoved(int id) {}
        @Override public void onDisplayChanged(int id) {
            if (!enabled) return;
            if (id == Display.DEFAULT_DISPLAY) {
                boolean on = isFrontScreenOn();
                if (on != frontScreenOn) {
                    frontScreenOn = on;
                    updateGravitySampling();
                }
                return;
            }
            if (id != REAR_DISPLAY) return;
            Display rear = rearDisplay();
            if (rear == null) return;
            int state = rear.getState();
            if (ownsQuickWake) {
                if (state == Display.STATE_ON) quickWasOn = true;
                else if (quickWasOn) ownsQuickWake = false;
            }
        }
    };

    private RearFlip() {
        wake = Firmware.method(PowerManager.class,"wakeUp",long.class,int.class,String.class,int.class);
        sleep = Firmware.method(PowerManager.class,"goToSleep",int.class,long.class,int.class,int.class);
        getDisplayType = Firmware.method(Display.class,"getType");
    }

    static void install(Module module,ClassLoader loader) {
        installWallpaperLock(module,loader);
        try {
            Class<?> host = Firmware.type(PACKAGE + ".SubScreenCenterApp",loader);
            RearFlip flip = new RearFlip();
            module.hook(Firmware.method(android.app.Instrumentation.class,"callApplicationOnCreate",Application.class))
                    .intercept(chain -> {
                        Object result = chain.proceed();
                        Application application = (Application) chain.getArg(0);
                        if (host.isInstance(application)) flip.main.post(() -> flip.start(application));
                        return result;
                    });
        } catch (RuntimeException | LinkageError error) {
            Firmware.log("RearFlip unavailable: "+error);
        }
    }

    private static void installWallpaperLock(Module module,ClassLoader loader) {
        Class<?> panel;
        try { panel = Firmware.type(PACKAGE+".MainPanel",loader); }
        catch (RuntimeException | LinkageError absent) { return; }
        boolean installed = false;
        for (String name : new String[]{"k2.r","k2.s","Z1.v","Z1.t","U1.C"}) {
            try {
                Class<?> press = Class.forName(name,false,loader);
                if (!Runnable.class.isAssignableFrom(press)) continue;
                java.lang.reflect.Field owner = null;
                for (var field : press.getDeclaredFields()) {
                    if (field.getType() == panel) { owner = field; break; }
                }
                if (owner == null) continue;
                owner.setAccessible(true);
                var panelField = owner;
                Method gate = press.getDeclaredMethod("Z1.t".equals(name) ? "e" : "g",MotionEvent.class);
                if (gate.getReturnType() != boolean.class) continue;
                module.hook(gate).intercept(chain -> wallpaperLocked(panelField.get(chain.getThisObject()))
                        ? false : chain.proceed());
                module.hook(press.getDeclaredMethod("run")).intercept(chain ->
                        wallpaperLocked(panelField.get(chain.getThisObject())) ? null : chain.proceed());
                Firmware.log("Rear wallpaper gesture: "+name);
                installed = true;
            } catch (ReflectiveOperationException | RuntimeException | LinkageError ignored) {}
        }
        if (!installed) Firmware.log("Rear wallpaper gesture: no compatible handler");
    }

    private static boolean wallpaperLocked(Object panel) {
        try {
            if (panel instanceof android.view.View view) {
                var state = view.getContext().getContentResolver().call(Config.URI,"features",null,null);
                return state != null && state.getBoolean(LOCK_WALLPAPER);
            }
        } catch (RuntimeException error) {
            Firmware.log("Rear wallpaper preference: "+error);
        }
        return false;
    }

    private void start(Application application) {
        try { com.backpad.pad.BackPadHook.register(application); }
        catch(RuntimeException e){ Firmware.log("BackPad diagnostic unavailable: "+e); }
        if (app != null) return;
        app = application;
        sensors = app.getSystemService(SensorManager.class);
        displays = app.getSystemService(DisplayManager.class);
        alarms = app.getSystemService(AlarmManager.class);
        try {
            PowerManager power = app.getSystemService(PowerManager.class);
            transition = power.newWakeLock(PowerManager.PARTIAL_WAKE_LOCK,"HyperBack:RearPosture");
            transition.setReferenceCounted(false);
            policy = app.createDeviceProtectedStorageContext()
                    .getSharedPreferences("hyperback_rear_policy",Context.MODE_PRIVATE);
            restorePolicy();
            app.getContentResolver().registerContentObserver(Config.topic("posture"),false,new ContentObserver(main) {
                @Override public void onChange(boolean selfChange) { load(); }
            });
            app.getContentResolver().registerContentObserver(Settings.Global.getUriFor("zen_mode"),false,new ContentObserver(main) {
                @Override public void onChange(boolean selfChange) {
                    if (rule == RearDisplayRules.DND && (wantSmart || wantFlip)) applyRule();
                }
            });
            IntentFilter timeChanges = new IntentFilter(Intent.ACTION_TIME_CHANGED);
            timeChanges.addAction(Intent.ACTION_TIMEZONE_CHANGED);
            app.registerReceiver(new BroadcastReceiver() {
                @Override public void onReceive(Context context,Intent intent) {
                    if (rule == RearDisplayRules.SCHEDULE && (wantSmart || wantFlip)) applyRule();
                }
            },timeChanges,null,main,Context.RECEIVER_NOT_EXPORTED);
            load();
        } catch (RuntimeException error) {
            Firmware.log("RearFlip: startup failed: "+error);
        }
    }

    private void load() {
        try {
            var state = app.getContentResolver().call(Config.URI,"features",null,null);
            if (state == null) throw new IllegalStateException("config unavailable");
            retries = 0;
            boolean master = state.getBoolean(RearDisplayRules.MASTER);
            wantSmart = master && state.getBoolean(RearDisplayRules.SMART);
            wantFlip = master && state.getBoolean(RearDisplayRules.FLIP);
            flipBackOff = state.getBoolean(RearDisplayRules.FLIP_BACK_OFF,true);
            rule = state.getInt(RearDisplayRules.RULE);
            startMinute = state.getInt(RearDisplayRules.START);
            endMinute = state.getInt(RearDisplayRules.END);
        } catch (RuntimeException failed) {
            if (retries++ < 5) main.postDelayed(this::load,1000);
            return;
        }
        applyRule();
    }

    private void applyRule() {
        if (alarms != null) alarms.cancel(ruleAlarm);
        boolean active = wantSmart || wantFlip;
        if (active && rule == RearDisplayRules.DND) {
            active = !isDnd();
        } else if (active && rule == RearDisplayRules.SCHEDULE) {
            ZonedDateTime now = ZonedDateTime.now();
            active = RearDisplayRules.inWindow(now.getHour()*60+now.getMinute(),startMinute,endMinute);
            if (alarms != null && startMinute != endMinute) {
                long next = RearDisplayRules.nextBoundary(now,startMinute,endMinute);
                try {
                    alarms.setExact(AlarmManager.RTC_WAKEUP,next,"HyperBack rear rule",ruleAlarm,main);
                } catch (RuntimeException denied) {
                    try { alarms.set(AlarmManager.RTC_WAKEUP,next,"HyperBack rear rule",ruleAlarm,main); }
                    catch (RuntimeException error) { Firmware.log("RearFlip: rule alarm failed: "+error); }
                }
            }
        }

        boolean smart = active && wantSmart;
        boolean quick = active && wantFlip;
        if (smartActive && !smart) {
            smartActive = false;
            main.removeCallbacks(retryAmbientSetting);
            restorePolicy();
        }
        if (!smart && !quick) {
            if (enabled) {
                enabled = false;
                displays.unregisterDisplayListener(rearDisplayListener);
                sensors.unregisterListener(this);
                main.removeCallbacks(commitPose);
                main.removeCallbacks(stopGravityAfterSettle);
                if (transition != null && transition.isHeld()) transition.release();
                pose = candidate = UNKNOWN;
            }
            postureSensor = gravitySensor = null;
            lastGravity = 0;
            lastVendorPose = UNKNOWN;
            gravityListening = frontScreenOn = false;
            quickActive = flipArmed = false;
            ownsQuickWake = quickWasOn = false;
            return;
        }

        if (!enabled && !startSensors()) return;
        if (quickActive != quick) {
            quickActive = quick;
            flipArmed = candidate == HELD;
            updateGravitySampling();
            if (!quick) ownsQuickWake = quickWasOn = false;
        }
        if (smart && !smartActive) {
            smartActive = true;
            if (pose != UNKNOWN) applySmartPose();
        }
    }

    private boolean isDnd() {
        try {
            NotificationManager manager = app.getSystemService(NotificationManager.class);
            int filter = manager == null ? NotificationManager.INTERRUPTION_FILTER_UNKNOWN
                    : manager.getCurrentInterruptionFilter();
            if (filter != NotificationManager.INTERRUPTION_FILTER_UNKNOWN) {
                return filter != NotificationManager.INTERRUPTION_FILTER_ALL;
            }
        } catch (RuntimeException ignored) {}
        return Settings.Global.getInt(app.getContentResolver(),"zen_mode",0) != 0;
    }

    private boolean startSensors() {
        if (rearDisplay() == null || sensors == null) {
            if (++displayRetries <= 4) main.postDelayed(this::applyRule,1200);
            return false;
        }
        displayRetries = 0;
        try {
            Sensor vendor = sensors.getDefaultSensor(UPSIDE_DOWN_SENSOR,true);
            if (vendor != null && vendor.isWakeUpSensor()
                    && sensors.registerListener(this,vendor,100_000,main)) postureSensor = vendor;
            frontScreenOn = isFrontScreenOn();
            startGravity();
            if (postureSensor == null && !gravityListening) return false;
            displays.registerDisplayListener(rearDisplayListener,main);
            Firmware.log("RearFlip posture: vendor="+(postureSensor != null)+", gravity="+gravityListening);
            return enabled = true;
        } catch (RuntimeException error) {
            sensors.unregisterListener(this);
            postureSensor = gravitySensor = null;
            gravityListening = false;
            Firmware.log("RearFlip: posture sensor error: "+error);
            return false;
        }
    }

    private boolean isFrontScreenOn() {
        Display front = displays.getDisplay(Display.DEFAULT_DISPLAY);
        return front != null && front.getState() == Display.STATE_ON;
    }

    private float previousZ = Float.NaN;
    private int samplingUs = GRAVITY_SAMPLE_US;
    private void sampleRate(int us) {
        if (!gravityListening || samplingUs == us) return;
        try {
            if (sensors.registerListener(this,gravitySensor,us,main)) samplingUs = us;
        } catch (RuntimeException ignored) { /* keep last rate */ }
    }
    private void updateGravitySampling() {
        main.removeCallbacks(stopGravityAfterSettle);
        if (lastVendorPose == UNKNOWN || (quickActive && frontScreenOn)) {
            startGravity();
            sampleRate(GRAVITY_SAMPLE_US);
            if (lastVendorPose != UNKNOWN) main.postDelayed(stopGravityAfterSettle,GRAVITY_SETTLE_MS);
        } else if (gravityListening) {
            // Without a valid Xiaomi wake-up event, keep the continuous fallback registered.
            main.postDelayed(stopGravityAfterSettle,GRAVITY_SETTLE_MS);
        }
    }

    private void sampleGravityForTransition() {
        startGravity();
        updateGravitySampling();
    }

    private void startGravity() {
        if (gravityListening) return;
        samplingUs = GRAVITY_SAMPLE_US;
        previousZ = Float.NaN;
        try {
            if (gravitySensor != null
                    && sensors.registerListener(this,gravitySensor,GRAVITY_SAMPLE_US,main)) {
                gravityListening = true;
                return;
            }
            for (Sensor source : new Sensor[]{
                    sensors.getDefaultSensor(Sensor.TYPE_GRAVITY,true),
                    sensors.getDefaultSensor(Sensor.TYPE_ACCELEROMETER,true),
                    sensors.getDefaultSensor(Sensor.TYPE_GRAVITY),
                    sensors.getDefaultSensor(Sensor.TYPE_ACCELEROMETER)}) {
                if (source != null && source != gravitySensor
                        && sensors.registerListener(this,source,GRAVITY_SAMPLE_US,main)) {
                    gravitySensor = source;
                    gravityListening = true;
                    return;
                }
            }
        } catch (RuntimeException error) {
            Firmware.log("RearFlip: gravity sensor unavailable: "+error);
        }
    }

    private void stopGravity() {
        if (gravityListening) sensors.unregisterListener(this,gravitySensor);
        gravityListening = false;
        lastGravity = 0;
    }

    private void applySmartPose() {
        policyRetries = 0;
        main.removeCallbacks(retryAmbientSetting);
        applyAmbientSetting();
    }

    private void applyAmbientSetting() {
        if (!smartActive || pose == UNKNOWN || pose != candidate) return;
        // The system owns the rear display's screen-on timeout and transition into AOD.
        if (!updatePolicy(pose == FACE_DOWN) && ++policyRetries < 3) {
            main.postDelayed(retryAmbientSetting,250);
        }
    }

    private boolean updatePolicy(boolean faceDown) {
        String target = faceDown ? "1" : "0";
        try {
            var resolver = app.getContentResolver();
            String current = Settings.Secure.getString(resolver,REAR_AOD);
            if (target.equals(current)) return true;
            var edit = policy.edit().putString("written",target);
            if (!policy.contains("written") || !java.util.Objects.equals(current,policy.getString("written",null))) {
                edit.putString("original",current);
            }
            if (!edit.commit()) return false;
            boolean written = Settings.Secure.putString(resolver,REAR_AOD,target)
                    && target.equals(Settings.Secure.getString(resolver,REAR_AOD));
            Firmware.log("RearFlip native AOD="+target+", applied="+written);
            return written;
        } catch (RuntimeException error) {
            Firmware.log("RearFlip: rear doze setting failed: "+error);
            return false;
        }
    }

    private void restorePolicy() {
        if (policy == null || !policy.contains("written")) return;
        try {
            var resolver = app.getContentResolver();
            String written = policy.getString("written",null);
            String current = Settings.Secure.getString(resolver,REAR_AOD);
            if (java.util.Objects.equals(written,current)
                    && !Settings.Secure.putString(resolver,REAR_AOD,policy.getString("original",null))) return;
            policy.edit().remove("original").remove("written").commit();
        } catch (RuntimeException error) {
            Firmware.log("RearFlip: rear doze setting restore failed: "+error);
        }
    }

    @Override public void onAccuracyChanged(Sensor sensor,int accuracy) {}

    @Override public void onSensorChanged(SensorEvent event) {
        if (!enabled || event.values.length == 0) return;
        int next;
        long now = SystemClock.elapsedRealtime();
        if (event.sensor == gravitySensor && gravityListening && event.values.length >= 3) {
            if (quickActive) {
                detectTurn(event);
                if (samplingUs > GRAVITY_SAMPLE_US && Math.abs(event.values[2]-previousZ) > 1.1f)
                    updateGravitySampling();
                previousZ = event.values[2];
            }
            lastGravity = now;
            float x = event.values[0], y = event.values[1], z = event.values[2];
            boolean nearFlat = z < -8.5f && x*x + y*y < 14f;
            boolean stillDown = candidate == FACE_DOWN && z < -7.2f && x*x + y*y < 23f;
            next = nearFlat || stillDown ? FACE_DOWN : HELD;
        } else if (event.sensor == postureSensor) {
            float value = event.values[0];
            if (value != 0f && value != 1f) return;
            next = value == 0f ? FACE_DOWN : HELD;
            if (lastVendorPose == next) return;
            lastVendorPose = next;
            sampleGravityForTransition();
            if (lastGravity != 0 && now - lastGravity < 300) return;
            if (quickActive && next == FACE_DOWN && (candidate == HELD || flipArmed)) quickWake();
            if (quickActive && next == HELD && candidate == FACE_DOWN) quickSleep();
            if (quickActive) flipArmed = next == HELD;
        } else return;

        if (candidate == next) return;
        candidate = next;
        main.removeCallbacks(commitPose);
        if (pose != next) {
            if (smartActive && !frontScreenOn && transition != null && !transition.isHeld()) {
                keepTransitionAwake();
            }
            main.postDelayed(commitPose,next == FACE_DOWN ? 180 : 120);
        }
    }

    private void keepTransitionAwake() {
        try {
            if (transition != null) transition.acquire(1800);
        } catch (RuntimeException error) {
            Firmware.log("RearFlip transition: "+error);
        }
    }

    private void detectTurn(SensorEvent event) {
        if (event.values.length < 3) return;
        float x = event.values[0], y = event.values[1], z = event.values[2];
        float magnitude = x*x + y*y + z*z;
        if (magnitude < 55f || magnitude > 155f) return;
        if (z > -1.5f) {
            if (!flipArmed) quickSleep();
            flipArmed = true;
        }
        else if (z < -5f && flipArmed) quickWake();
    }

    private void quickWake() {
        flipArmed = false;
        long now = SystemClock.uptimeMillis();
        if (lastQuickWake != 0 && now - lastQuickWake < 900) return;
        Display rear = rearDisplay();
        PowerManager power = app.getSystemService(PowerManager.class);
        if (rear == null || power == null || rear.getState() == Display.STATE_ON) return;
        try {
            wake.invoke(power,now,2,"HyperBack:RearTurn",REAR_DISPLAY);
            lastQuickWake = now;
            ownsQuickWake = true;
            quickWasOn = false;
        } catch (ReflectiveOperationException | RuntimeException error) {
            Firmware.log("RearFlip: quick wake failed: "+error);
        }
    }

    private void quickSleep() {
        if (!flipBackOff || !ownsQuickWake || (smartActive && pose == FACE_DOWN)) return;
        Display rear = rearDisplay();
        PowerManager power = app.getSystemService(PowerManager.class);
        if (rear == null || power == null) return;
        ownsQuickWake = quickWasOn = false;
        try {
            sleep.invoke(power,REAR_DISPLAY,SystemClock.uptimeMillis(),0,NO_DOZE);
        } catch (ReflectiveOperationException | RuntimeException error) {
            Firmware.log("RearFlip: reverse turn sleep failed: "+error);
        }
    }

    private Display rearDisplay() {
        Display rear = displays == null ? null : displays.getDisplay(REAR_DISPLAY);
        try {
            if (rear == null || !Integer.valueOf(1).equals(getDisplayType.invoke(rear))) return null;
            return rear;
        } catch (ReflectiveOperationException | RuntimeException error) {
            Firmware.log("RearFlip: cannot identify rear display: "+error);
            return null;
        }
    }

}
