package dev.hyperback.gestures;

import android.app.Activity;
import android.content.*;
import android.database.ContentObserver;
import android.graphics.*;
import android.hardware.display.DisplayManager;
import android.os.*;
import android.view.*;
import android.widget.FrameLayout;
import java.lang.ref.WeakReference;

/** Charge scene within the native rear launcher, below its notification panels. */
final class RearCharge extends View {
    static final String ENABLED = "rear_charge_animation", KEEP = "rear_charge_keep";
    static final String STYLE = "rear_charge_style", AMBIENT = "rear_charge_ambient";
    private static final int BATTERY = 1, REAR_DISPLAY = 1;
    private static final String QUICK_CHARGE = "miui.intent.action.ACTION_QUICK_CHARGE_TYPE";
    private static final String MAX_POWER = "miui.intent.extra.POWER_MAX";

    private static WeakReference<RearCharge> current = new WeakReference<>(null);
    private static boolean dreaming;

    static int style(SharedPreferences prefs) {
        return prefs.getInt(STYLE,0) == BATTERY ? BATTERY : 0;
    }

    private final View home, notifications;
    private final PowerManager.WakeLock drawLock;
    private final Handler handler = new Handler(Looper.getMainLooper());
    private final DisplayManager displays;
    private final Paint paint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final GlassV3 v3 = new GlassV3();
    private boolean enabled, keep, staticOnDoze, plugged, live, ambient;
    private int level, style, watts;
    private boolean batteryReceiverRegistered, powerReceiverRegistered, monitoringScene;
    private long start;
    private long finishAt;
    private float frozenTime=.9f;
    private final Runnable expire = this::refresh;
    private final Runnable nextFrame = new Runnable(){
        @Override public void run(){
            if(frameSkip>0){frameSkip--; postOnAnimation(this);}
            else invalidate();
        }
    };
    private int frameSkip;
    private final ViewTreeObserver.OnPreDrawListener frame = () -> { refresh(); return true; };
    private final ContentObserver settings = new ContentObserver(handler) {
        @Override public void onChange(boolean selfChange) { load(); }
    };
    private final BroadcastReceiver battery = new BroadcastReceiver() {
        @Override public void onReceive(Context context,Intent intent) { readBattery(intent); }
    };
    private final BroadcastReceiver chargingPower = new BroadcastReceiver() {
        @Override public void onReceive(Context context,Intent intent) { readChargingPower(intent); }
    };
    private final DisplayManager.DisplayListener displayListener = new DisplayManager.DisplayListener() {
        @Override public void onDisplayAdded(int id) {}
        @Override public void onDisplayRemoved(int id) { if (id == REAR_DISPLAY) refresh(); }
        @Override public void onDisplayChanged(int id) { if (id == REAR_DISPLAY) refresh(); }
    };

    static void install(Module module,ClassLoader loader) {
        installDreamTransition(module,loader);
        try {
            Class<?> launcher = Firmware.type(RearFlip.PACKAGE+".SubScreenLauncher",loader);
            module.hook(launcher.getDeclaredMethod("onCreate",Bundle.class)).intercept(chain -> {
                Object result = chain.proceed();
                try {
                    Activity activity = (Activity)chain.getThisObject();
                    Display display = activity.getDisplay();
                    if (display == null || display.getDisplayId() != REAR_DISPLAY) return result;
                    var resources = activity.getResources();
                    int homeId = resources.getIdentifier("main_panel","id",RearFlip.PACKAGE);
                    int notificationId = resources.getIdentifier("notification_panel","id",RearFlip.PACKAGE);
                    View notice = activity.findViewById(notificationId);
                    View home = activity.findViewById(homeId);
                    if (home == null || notice == null || !(home.getParent() instanceof FrameLayout parent)
                            || notice.getParent() != parent) return result;
                    RearCharge scene = new RearCharge(activity,home,notice);
                    int homeIndex = parent.indexOfChild(home);
                    int noticeIndex = parent.indexOfChild(notice);
                    if (noticeIndex > homeIndex) {
                        parent.addView(scene,homeIndex+1,new FrameLayout.LayoutParams(-1,-1));
                    } else if (home instanceof FrameLayout homePanel) {
                        homePanel.addView(scene,new FrameLayout.LayoutParams(-1,-1));
                    }
                } catch (RuntimeException | LinkageError error) {
                    Firmware.log("RearCharge attach: "+error);
                }
                return result;
            });
        } catch (ReflectiveOperationException | RuntimeException | LinkageError error) {
            Firmware.log("RearCharge unavailable: "+error);
        }
    }

    private static void installDreamTransition(Module module,ClassLoader loader) {
        try {
            Class<?> service = Firmware.type(RearFlip.PACKAGE+".doze.DozeService",loader);
            for (String callback : new String[]{"onDreamingStarted","onDreamingStopped"}) {
                boolean starting = "onDreamingStarted".equals(callback);
                module.hook(service.getDeclaredMethod(callback)).intercept(chain -> {
                    Object result = chain.proceed();
                    dreaming = starting;
                    RearCharge scene = current.get();
                    if (scene != null) scene.refresh();
                    return result;
                });
            }
        } catch (ReflectiveOperationException | RuntimeException | LinkageError error) {
            Firmware.log("RearCharge dream transition: "+error);
        }
    }

    boolean expandedPreview;
    static View preview(Context context,int style,int level) {
        RearCharge demo = new RearCharge(context,null,null);
        demo.style = style;
        if(style!=BATTERY) AlphaFlow.warmUp(context);
        demo.level = level;
        demo.watts = 90;
        demo.live = true;
        demo.start = SystemClock.uptimeMillis();
        demo.setVisibility(VISIBLE);
        return demo;
    }

    @Override protected void onMeasure(int widthSpec,int heightSpec) {
        if (home!=null) { super.onMeasure(widthSpec,heightSpec); return; }
        int w=MeasureSpec.getSize(widthSpec);
        Display rear=displays==null?null:displays.getDisplay(REAR_DISPLAY);
        float ratio=596f/976f;
        if(rear!=null && rear.getDisplayId()!=Display.DEFAULT_DISPLAY){
            Display.Mode mode=rear.getMode();
            int x=mode.getPhysicalWidth(),y=mode.getPhysicalHeight();
            if(x>0 && y>0) ratio=Math.min(x,y)/(float)Math.max(x,y);
        }
        setMeasuredDimension(w,resolveSize(Math.round(w*ratio),heightSpec));
    }
    @Override protected void onSizeChanged(int w,int h,int oldW,int oldH){
        super.onSizeChanged(w,h,oldW,oldH);
        if(home==null){
            setOutlineProvider(new ViewOutlineProvider(){
                public void getOutline(View v,android.graphics.Outline o){o.setRoundRect(0,0,w,h,h*.13f);}
            });
            setClipToOutline(true);
        }
    }

    private RearCharge(Context context,View home,View notifications) {
        super(context);
        this.home = home;
        this.notifications = notifications;
        displays = context.getSystemService(DisplayManager.class);
        drawLock = home == null ? null : rearDrawLock(context);
        setVisibility(INVISIBLE);
        setImportantForAccessibility(IMPORTANT_FOR_ACCESSIBILITY_NO);
        paint.setTextAlign(Paint.Align.CENTER);
        paint.setTypeface(Typeface.create("sans-serif-medium",Typeface.NORMAL));
    }

    private static PowerManager.WakeLock rearDrawLock(Context context) {
        try {
            PowerManager power = context.getSystemService(PowerManager.class);
            // Xiaomi's native rear dream uses the same display-local DRAW_WAKE_LOCK for a brief redraw.
            var lock = (PowerManager.WakeLock) Firmware.call(power,"newWakeLock",
                    new Class<?>[]{int.class,String.class,int.class},128,"HyperBack:RearChargeFrame",REAR_DISPLAY);
            if (lock != null) lock.setReferenceCounted(false);
            return lock;
        } catch (RuntimeException | LinkageError unavailable) {
            Firmware.log("RearCharge draw lock: "+unavailable);
            return null;
        }
    }

    @Override protected void onAttachedToWindow() {
        super.onAttachedToWindow();
        if (home == null) return;
        current = new WeakReference<>(this);
        Context context = getContext();
        context.getContentResolver().registerContentObserver(Config.topic("rear_power"),false,settings);
        load();
    }

    private void startBatteryMonitoring() {
        if (batteryReceiverRegistered) return;
        Context context = getContext();
        Intent snapshot = context.registerReceiver(battery,new IntentFilter(Intent.ACTION_BATTERY_CHANGED));
        batteryReceiverRegistered = true;
        if (snapshot != null) readBattery(snapshot);
        try {
            Intent power = context.registerReceiver(chargingPower,new IntentFilter(QUICK_CHARGE),
                    null,handler,Context.RECEIVER_NOT_EXPORTED);
            powerReceiverRegistered = true;
            if (power != null) readChargingPower(power);
        } catch (RuntimeException error) {
            Firmware.log("RearCharge maximum power broadcast: "+error);
        }
    }

    private void stopBatteryMonitoring() {
        if (batteryReceiverRegistered) {
            getContext().unregisterReceiver(battery);
            batteryReceiverRegistered = false;
        }
        if (powerReceiverRegistered) {
            getContext().unregisterReceiver(chargingPower);
            powerReceiverRegistered = false;
        }
        plugged = false;
        watts = 0;
    }

    private void monitorScene(boolean needed) {
        if (monitoringScene == needed) return;
        monitoringScene = needed;
        if (needed) {
            if (displays != null) displays.registerDisplayListener(displayListener,handler);
            getViewTreeObserver().addOnPreDrawListener(frame);
        } else {
            getViewTreeObserver().removeOnPreDrawListener(frame);
            if (displays != null) displays.unregisterDisplayListener(displayListener);
            handler.removeCallbacks(expire);
            removeCallbacks(nextFrame);
        }
    }

    @Override protected void onDetachedFromWindow() {
        if (home == null) { removeCallbacks(nextFrame); super.onDetachedFromWindow(); return; }
        monitorScene(false);
        stopBatteryMonitoring();
        if (drawLock != null && drawLock.isHeld()) drawLock.release();
        if (current.get() == this) current.clear();
        getContext().getContentResolver().unregisterContentObserver(settings);
        enabled = live = ambient = false;
        setVisibility(INVISIBLE);
        super.onDetachedFromWindow();
    }

    private void load() {
        try {
            Bundle state = getContext().getContentResolver().call(Config.URI,"features",null,null);
            enabled = state != null && state.getBoolean(ENABLED);
            keep = state != null && state.getBoolean(KEEP);
            boolean nextAmbient = state != null && state.getBoolean(AMBIENT);
            int nextStyle = state == null ? 0 : state.getInt(STYLE);
            boolean changed = nextAmbient != staticOnDoze || nextStyle != style;
            staticOnDoze = nextAmbient;
            style = nextStyle;
            if(enabled && style!=BATTERY && plugged) AlphaFlow.warmUp(getContext());
            if (enabled) startBatteryMonitoring();
            else stopBatteryMonitoring();
            monitorScene(enabled && plugged);
            refresh();
            if (changed) updateFrame();
        } catch (RuntimeException error) {
            Firmware.log("RearCharge settings: "+error);
        }
    }

    private void readBattery(Intent state) {
        if (!enabled || !batteryReceiverRegistered) return;
        boolean nowPlugged = state.getIntExtra(BatteryManager.EXTRA_PLUGGED,0) != 0;
        int scale = state.getIntExtra(BatteryManager.EXTRA_SCALE,100);
        int next = Math.max(0,Math.min(100,100*state.getIntExtra(BatteryManager.EXTRA_LEVEL,0)/Math.max(1,scale)));
        if (next == level && nowPlugged == plugged) return;
        if(nowPlugged && next==100 && level==99 && live && !ambient && isShown()){
            finishAt=SystemClock.uptimeMillis()+850;
            frozenTime=(finishAt-start)*.001f;
        } else {
            finishAt=0;
            frozenTime=.9f;
        }
        plugged = nowPlugged;
        if (!plugged) watts = 0;
        level = next;
        monitorScene(plugged);
        refresh();
        updateFrame();
    }

    private void readChargingPower(Intent status) {
        if (!enabled || !powerReceiverRegistered) return;
        int next = status.getIntExtra(MAX_POWER,0);
        if (!plugged || next < 1) next = 0;
        if (watts == next) return;
        watts = next;
        updateFrame();
    }

    private String chargingLabel() {
        if (level == 100) return "充电完成";
        return watts > 0 ? watts+"W MAX" : "充电中";
    }

    private void refresh() {
        Display display = getDisplay();
        int state = display == null || display.getDisplayId() != REAR_DISPLAY
                ? Display.STATE_OFF : display.getState();
        boolean doze = state == Display.STATE_DOZE || state == Display.STATE_DOZE_SUSPEND;
        boolean allowed = enabled && plugged && getWindowVisibility() == VISIBLE;
        boolean nextLive = allowed && state == Display.STATE_ON && !dreaming;
        boolean nextAmbient = allowed && staticOnDoze && (doze || (dreaming && state == Display.STATE_ON));
        long now = SystemClock.uptimeMillis();
        if (nextLive && !live) {
            start = now;
            finishAt=0;
            frozenTime=.9f;
            handler.postDelayed(expire,5000);
        } else if (!nextLive && live) {
            handler.removeCallbacks(expire);
            removeCallbacks(nextFrame);
        }
        boolean changeMode = nextAmbient != ambient;
        live = nextLive;
        ambient = nextAmbient;
        boolean visible = !notifications.isShown() && (ambient || (live && home.isShown() && (keep || now-start < 5000)));
        int next = visible ? VISIBLE : INVISIBLE;
        int previous = getVisibility();
        if (previous != next || changeMode) {
            if (previous == VISIBLE && next != VISIBLE) {
                removeCallbacks(nextFrame);
                pulseDrawLock(state);
            }
            setVisibility(next);
            updateFrame();
        }
    }

    private void updateFrame() {
        if (getVisibility() != VISIBLE) return;
        Display display = getDisplay();
        if (ambient && display != null) pulseDrawLock(display.getState());
        invalidate();
    }

    private void pulseDrawLock(int state) {
        if (state != Display.STATE_DOZE_SUSPEND || drawLock == null) return;
        try { drawLock.acquire(300); }
        catch (RuntimeException error) { Firmware.log("RearCharge ambient frame: "+error); }
    }

    @Override protected void onDraw(Canvas canvas) {
        if ((!live && !ambient) || (notifications != null && notifications.isShown())) return;
        int width = getWidth(), height = getHeight();
        if (width <= 0 || height <= 0) return;
        long elapsed = SystemClock.uptimeMillis()-start;
        float fraction = level/100f;

        boolean motion=android.animation.ValueAnimator.areAnimatorsEnabled();
        boolean full=level==100 && start+elapsed>=finishAt;
        float seconds = ambient || !motion ? .9f : full ? frozenTime : elapsed/1000f;
        float center = width*(style==BATTERY?.84f:.67f);
        v3.draw(getContext(),canvas,width,height,style==BATTERY?2:1,level,fraction,seconds,
                ambient || full || !motion,ambient);
        paint.setColor(ambient ? 0xffbfcbd1 : Color.WHITE);
        if (style == BATTERY) paint.setShadowLayer(height*.012f,0,height*.005f,0x9900080d);
        paint.setFakeBoldText(style == BATTERY);
        paint.setTextSize(height*(style == BATTERY ? .19f : .23f));
        float available=width*(style==BATTERY?.231f:.54f);
        if(paint.measureText("100%")>available)paint.setTextSize(paint.getTextSize()*available/paint.measureText("100%"));
        canvas.drawText(level+"%",center,height*.54f,paint);
        paint.setFakeBoldText(false);
        if (watts > 0 && level < 100) {
            paint.setColor(ambient ? 0xff99801f : 0xffffcc00);
        } else {
            paint.setColor(ambient ? 0xff89979d : 0xffedf7fa);
        }
        paint.setTextSize(height*(style == BATTERY ? .068f : .067f));
        String subtitle=chargingLabel();
        float span=paint.measureText(subtitle);
        if(span>available)paint.setTextSize(paint.getTextSize()*available/span);
        canvas.drawText(subtitle,center,height*(style==BATTERY?.655f:.67f),paint);
        paint.clearShadowLayer();
        if (motion && live && !ambient && !full && (home != null || (isShown() && getWindowVisibility()==VISIBLE && (expandedPreview || elapsed < 4200)))) {
            removeCallbacks(nextFrame);
            // Vsync rather than millisecond timers. Skip alternate pulses at 120 Hz.
            Display display=getDisplay();
            frameSkip=display!=null && display.getRefreshRate()>=110f ? 1 : 0;
            postOnAnimation(nextFrame);
        }
    }
}
