package dev.hyperback.gestures;

import android.app.KeyguardManager;
import android.content.*;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.PixelFormat;
import android.graphics.PorterDuff;
import android.os.*;
import android.view.*;
import android.widget.FrameLayout;
import android.widget.TextView;

final class ScreenCharge extends BroadcastReceiver {
    private final Handler main = new Handler(Looper.getMainLooper());
    private final Runnable opaqueDismiss = this::dismiss;
    private Context context;
    private final Runnable showPending = () -> tryShow(context);
    private WindowManager windows;
    private FrameLayout layer;
    private WaveView wave;
    private boolean initialized, plugged;
    private long lastConnection = -5000;
    private boolean pending;
    private boolean configurationKnown, enabled, listening;
    private final IntentFilter events = new IntentFilter(Intent.ACTION_BATTERY_CHANGED);
    private int broadcastLevel = -1;
    private int chargingLimitWatts;
    static volatile long lastNativeAnimation = -5000;
    private static ScreenCharge active;
    private long lastOverlay = -5000;

    static void install(Module module, ClassLoader loader) {
        module.hook(Firmware.method(android.app.Instrumentation.class,"callApplicationOnCreate",android.app.Application.class))
                .intercept(chain -> {
            Object result = chain.proceed();
            Context context = (Context)chain.getArg(0);
            ScreenCharge receiver = new ScreenCharge();
                receiver.context = context;
            active = receiver;
            IntentFilter filter = receiver.events;
            filter.addAction(Intent.ACTION_SCREEN_OFF);
            filter.addAction(Intent.ACTION_SCREEN_ON);
            filter.addAction(Intent.ACTION_POWER_CONNECTED);
            filter.addAction(Intent.ACTION_POWER_DISCONNECTED);
            
            context.getContentResolver().registerContentObserver(Config.topic("front_power"),false,
                    new android.database.ContentObserver(receiver.main) {
                        @Override public void onChange(boolean selfChange) {
                            receiver.readEnabled();
                        }
                    });
                receiver.readEnabled();
            return result;
        });
        try {
            Class<?> controller = Firmware.type("com.miui.charge.MiuiChargeController", loader);
            module.hook(Firmware.method(controller,"showChargeAnimation",int.class)).intercept(chain -> {
                ScreenCharge receiver = active;
                if (receiver != null && Looper.myLooper() == Looper.getMainLooper()) {
                    try {
                        Object host = chain.getThisObject();
                        Context context = (Context) Firmware.field(host,"mContext");
                        if (!Boolean.TRUE.equals(Firmware.field(host,"mChargeAnimationShowing"))
                                && receiver.replaceUnlocked(context)) return null;
                    } catch (RuntimeException failure) {
                        Firmware.log("Screen charge fallback: "+failure);
                    }
                }
                return chain.proceed();
            });
        } catch (RuntimeException | LinkageError failure) {
            Firmware.log("Screen charge controller unavailable: "+failure);
        }
    }

    private void readEnabled() {
        try {
            Bundle options = context.getContentResolver().call(Config.URI,"features",null,null);
            configurationKnown = options != null;
            if (!configurationKnown) return;
            enabled = options.getBoolean("charge");
            if (enabled && !listening) {
                initialized = false;
                context.registerReceiver(this,events,Context.RECEIVER_NOT_EXPORTED);
                listening = true;
            }
            if (!enabled) {
                if (listening) { context.unregisterReceiver(this); listening = false; }
                broadcastLevel = -1;
                chargingLimitWatts = 0;
                lastConnection = lastOverlay = -5000;
                pending = false;
                main.removeCallbacks(showPending);
                dismiss();
            }
        } catch (RuntimeException error) {
            configurationKnown = false;
            Firmware.log("Screen charge settings: "+error);
        }
    }

    private void queueShow() {
        main.removeCallbacks(showPending);
        main.postDelayed(showPending,350);
    }

    @Override public void onReceive(Context context,Intent intent) {
        if (!enabled) return;
        String action = intent.getAction();
        if (Intent.ACTION_SCREEN_OFF.equals(action)) {
            main.removeCallbacks(showPending);
            dismiss();
            return;
        }
        if (Intent.ACTION_POWER_DISCONNECTED.equals(action)) {
            pending = false;
            main.removeCallbacks(showPending);
            plugged = false;
            lastConnection = -5000;
            lastOverlay = -5000;
            dismiss();
            return;
        }
        if (Intent.ACTION_SCREEN_ON.equals(action)) {
            if (pending) queueShow();
            return;
        }
        if (Intent.ACTION_BATTERY_CHANGED.equals(action)) {
            int level = intent.getIntExtra(BatteryManager.EXTRA_LEVEL,-1);
            int maximum = intent.getIntExtra(BatteryManager.EXTRA_SCALE,0);
            int current = intent.getIntExtra("max_charging_current",0);
            int voltage = intent.getIntExtra("max_charging_voltage",0);
            chargingLimitWatts = current > 0 && voltage > 0 ? (int)Math.round(current*(double)voltage/1e12) : 0;
            if (level >= 0 && maximum > 0) broadcastLevel = Math.round(level*100f/maximum);
        }
        boolean connected = Intent.ACTION_POWER_CONNECTED.equals(action)
                || intent.getIntExtra(BatteryManager.EXTRA_PLUGGED,0) != 0;
        boolean entered = connected && (Intent.ACTION_POWER_CONNECTED.equals(action) || (initialized && !plugged));
        initialized = true;
        plugged = connected;
        long now = SystemClock.uptimeMillis();
        if (!entered || now-lastConnection < 2200) return;
        if (!configurationKnown) readEnabled();
        if (!enabled) return;
        lastConnection = now;
        pending = true;
        queueShow();
    }

    private void tryShow(Context context) {
        if (!pending || SystemClock.uptimeMillis()-lastConnection > 3500) { pending = false; return; }
        if (!context.getSystemService(PowerManager.class).isInteractive()) return;
        pending = false;
        boolean locked = context.getSystemService(KeyguardManager.class).isKeyguardLocked();
        if (locked && SystemClock.uptimeMillis()-lastNativeAnimation < 2000) return;
        try {
            Bundle config = context.getContentResolver().call(Config.URI,"features",null,null);
            if (config == null || !config.getBoolean("charge") || (!locked && !config.getBoolean("chargeScreen"))) return;
            showConfigured(context,config);
        } catch (RuntimeException e) {
            dismiss();
            Firmware.log("Screen charge: "+e);
        }
    }

    private boolean replaceUnlocked(Context context) {
        if (configurationKnown && !enabled) return false;
        if (!context.getSystemService(PowerManager.class).isInteractive()
                || context.getSystemService(KeyguardManager.class).isKeyguardLocked()) return false;
        Bundle config = context.getContentResolver().call(Config.URI,"features",null,null);
        if (config == null || !config.getBoolean("chargeScreen")) return false;
        boolean shown = showConfigured(context,config);
        if (shown) {
            pending = false;
            main.removeCallbacks(showPending);
        }
        return shown;
    }

    private boolean showConfigured(Context context, Bundle config) {
        if (SystemClock.uptimeMillis()-lastOverlay < 3500) return true;
        int level = broadcastLevel >= 0 ? broadcastLevel
                : context.getSystemService(BatteryManager.class).getIntProperty(BatteryManager.BATTERY_PROPERTY_CAPACITY);
        if (level < 0 || level > 100 || !show(context,level,config.getInt("chargeStyle") == 2)) return false;
        lastOverlay = SystemClock.uptimeMillis();
        return true;
    }

    private boolean show(Context context,int percent,boolean glass) {
        dismiss();
        int type = WindowManager.LayoutParams.TYPE_SYSTEM_ERROR;
        Display display = context.getSystemService(android.hardware.display.DisplayManager.class).getDisplay(0);
        if (display == null) return false;
        Context window = context.createDisplayContext(display).createWindowContext(type,null);
        windows = window.getSystemService(WindowManager.class);
        layer = new FrameLayout(window) {
            @Override public void draw(Canvas canvas) {
                canvas.drawColor(Color.BLACK,PorterDuff.Mode.SRC);
                super.draw(canvas);
            }
        };
        layer.setImportantForAccessibility(View.IMPORTANT_FOR_ACCESSIBILITY_NO_HIDE_DESCENDANTS);
        layer.setBackgroundColor(android.graphics.Color.BLACK);
        // A touch-through alert window is capped by Window Manager's obscuring opacity limit.
        layer.setOnClickListener(view -> dismiss());
        wave = new WaveView(window,error -> Firmware.log("Charge gradient: "+error),glass);
        wave.setProgress(percent);
        layer.addView(wave,new FrameLayout.LayoutParams(-1,-1));
        TextView label = new TextView(window);
        label.setText(glass ? percent+"%\n"+(percent==100?"充电完成":chargingLimitWatts > 0
                ? "最高 "+chargingLimitWatts+" W" : "充电中") : percent+"%  ·  充电中");
        if(glass){
            android.text.SpannableString text=new android.text.SpannableString(label.getText());
            text.setSpan(new android.text.style.RelativeSizeSpan(.43f),text.toString().indexOf('\n')+1,text.length(),33);
            label.setText(text);
        }
        label.setTextSize(glass?56:32);
        label.setTextColor(0xfff1faff);
        label.setShadowLayer(10,0,2,0xbd152739);
        label.setGravity(Gravity.CENTER);
        FrameLayout.LayoutParams labelParams = new FrameLayout.LayoutParams(-1,-1);
        layer.addView(label,labelParams);
        WindowManager.LayoutParams params = new WindowManager.LayoutParams(-1,-1,type,
                WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE | WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN,
                PixelFormat.OPAQUE);
        params.setFitInsetsTypes(0);
        params.alpha = 1f;
        params.windowAnimations = 0;
        params.layoutInDisplayCutoutMode = WindowManager.LayoutParams.LAYOUT_IN_DISPLAY_CUTOUT_MODE_ALWAYS;
        params.setTitle("HyperBack charging");
        try {
            windows.addView(layer,params);
        } catch (RuntimeException failure) {
            layer = null;
            wave = null;
            throw failure;
        }
        wave.startAnim();
        main.postDelayed(opaqueDismiss,2820);
        return true;
    }

    private void dismiss() {
        main.removeCallbacks(opaqueDismiss);
        FrameLayout old = layer;
        layer = null;
        if (wave != null) { wave.stopAnim(); wave = null; }
        if (old == null) return;
        if (old.isAttachedToWindow()) windows.removeViewImmediate(old);
    }
}
