package dev.hyperback.gestures;

import android.app.KeyguardManager;
import android.content.Context;
import android.database.ContentObserver;
import android.graphics.Point;
import android.hardware.display.DisplayManager;
import android.os.Handler;
import android.os.HandlerThread;
import android.os.SystemClock;
import android.provider.Settings;
import android.view.Display;
import android.view.InputDevice;
import android.view.InputEvent;
import android.view.KeyEvent;
import android.view.MotionEvent;
import android.view.ViewConfiguration;
import java.lang.reflect.Method;

/** Owns bottom-center taps before the phone's navigation gesture monitors receive them. */
public final class Module extends io.github.libxposed.api.XposedModule {
    private static final long DOUBLE_MS = 180;
    private volatile Region region;
    private int cornerSide;
    private float cornerScale = 1f;
    private Handler worker;
    private Context context;
    private Object input;
    private volatile Method filter;
    private Method motionDisplayId;
    private volatile Object inputManagerService;
    private java.lang.reflect.Field installedInputFilter;
    private boolean reportedPointerFallback;
    private volatile boolean mbackHaptic;
    private final PointerTap pointerTap = new PointerTap();
    private volatile MotionEvent down;
    private int downFlags, zone, pendingZone, pendingKey;
    private int[] keys;
    private int[] configuredKeys;
    private int tapKey, doubleKey, holdKey, swipeKey;
    private boolean swipeOnly, swiped, visualDown;
    private Object inputService;
    private NativeTap pendingNative, firstNative;
    private boolean nativeHold;
    private String[] apps;
    private boolean expanded, cornerExpanded, recording;
    private final VoiceBridge voice = new VoiceBridge();
    private ExtraActions extras;
    private float slop;
    private int doubleSlop;
    private boolean second, held, pending;
    private float firstX, firstY;
    private long firstUp;

    private static final class Region {
        final float center, halfWidth, top, bottom, swipeTop, swipeDistance, pointerTop;
        Region(float center, float halfWidth, float top, float bottom, float swipeTop, float swipeDistance, float pointerTop) {
            this.center = center;
            this.halfWidth = halfWidth;
            this.top = top;
            this.bottom = bottom;
            this.swipeTop = swipeTop;
            this.swipeDistance = swipeDistance;
            this.pointerTop = pointerTop;
        }
        boolean contains(float x, float y) {
            return Math.abs(x - center) <= halfWidth && y >= top && y < bottom;
        }
    }

    private String processName;
    private volatile long checkLoggingAt;
    private volatile boolean recordXposed;

    private void writeModuleLog(String message) {
        long now = SystemClock.uptimeMillis();
        if (now >= checkLoggingAt) {
            checkLoggingAt=now+1800;
            try {
                Context app = context;
                if (app == null) app = (Context)Firmware.call(
                        Firmware.type("android.app.ActivityThread",null),"currentApplication");
                if (app != null) {
                    var state = app.getContentResolver().call(Config.URI,"logging",null,null);
                    recordXposed = state != null && state.getBoolean("enabled");
                }
            } catch (RuntimeException ignored) {}
        }
        android.util.Log.i("HyperBack",message);
        if (recordXposed) log(android.util.Log.INFO,"HyperBack",message);
    }
    private boolean originalGestureEngine;
    private android.content.SharedPreferences startup;
    private boolean paused = true;

    @Override public void onModuleLoaded(ModuleLoadedParam info) {
        processName = info.getProcessName();
        try {
            startup = getRemotePreferences(HyperBackApp.MMGG_ENGINE);
            paused = startup.getBoolean("safe_mode",false);
            if (!paused && android.os.Build.VERSION.SDK_INT >= 33) {
                var flags = getRemotePreferences(com.leaf.hyperdragshare.codex.HookFeatureFlags.PREFS);
                originalGestureEngine = flags.getBoolean("gestures", startup.getBoolean("enabled",false));
            }
        }
        catch (RuntimeException ignored) {}
        Firmware.logger = this::writeModuleLog;
    }

    @Override public void onPackageReady(PackageReadyParam pkg) {
        if (!pkg.isFirstPackage()) return;
        if (!paused && processName.equals(pkg.getPackageName())) {
            try {
                if ("com.miui.home".equals(processName)||"com.android.systemui".equals(processName)) DockBridge.install(this,pkg.getClassLoader(),startup,processName);
            } catch (RuntimeException | LinkageError error) { Firmware.log("Dock: "+error); }
            try {
                if ("com.android.systemui".equals(processName) && startup.getBoolean("net_on",false))
                    SpeedIndicator.install(this,pkg.getClassLoader(),startup);
            } catch (RuntimeException | LinkageError error) { Firmware.log("Display options: "+error); }
        }
        if (GameFollowUp.PACKAGE.equals(pkg.getPackageName())) {
            GameRatio.installToolbox(this,pkg.getClassLoader());
            GameFollowUp.install(this,pkg.getClassLoader());
            SidebarAppearance.install(this,pkg.getClassLoader());
        }
        if (RearFlip.PACKAGE.equals(processName) && RearFlip.PACKAGE.equals(pkg.getPackageName())) {
            RearFlip.install(this,pkg.getClassLoader());
            RearCharge.install(this,pkg.getClassLoader());
        }
        if (!pkg.getPackageName().equals(processName)) return;
        if (originalGestureEngine && ("com.android.systemui".equals(processName) || "com.miui.home".equals(processName))) {
            try {
                var flags = com.leaf.hyperdragshare.codex.HookFeatureFlags.read(
                        getRemotePreferences(com.leaf.hyperdragshare.codex.HookFeatureFlags.PREFS));
                com.leaf.hyperdragshare.codex.HookFeatureFlags.setStartup(
                        new com.leaf.hyperdragshare.codex.HookFeatureFlags(false,flags.freeform(),flags.gesturesOverride()));
                com.leaf.hyperdragshare.compat.xposed.LegacyBridge.bindGestureRuntime(
                        this,processName,processName,pkg.getClassLoader());
            } catch (RuntimeException | LinkageError error) {
                Firmware.log("MMGG gesture runtime unavailable: "+error);
            }
        }
        if (NativeCornerGestures.isLauncher(processName) || NativeCornerGestures.SYSTEM_UI.equals(processName)) {
            try { NativeCornerGestures.install(this,pkg.getClassLoader(),processName); }
            catch (RuntimeException | LinkageError error) { Firmware.log("Corner gesture range unavailable: "+error); }
        }
        if (VoiceBridge.PKG.equals(processName)) VoiceBridge.install(this,pkg.getClassLoader());
        if ("com.android.systemui".equals(processName)) {
            ClassLoader loader = pkg.getClassLoader();
            DualMobileSignal.install(this,loader);
            try { new PillAppearance().install(this,loader); }
            catch (RuntimeException | LinkageError e) { Firmware.log("Pill appearance unavailable: "+e); }
            new CornerTrial().install(this,loader);
            ChargeAnimation.install(this,loader);
            if (android.os.Build.VERSION.SDK_INT >= 33) {
                try { ScreenCharge.install(this,loader); }
                catch (RuntimeException | LinkageError e) { Firmware.log("Screen charge unavailable: "+e); }
            }
        }
    }

    private final ProtectionModule protection=new ProtectionModule(this);
    private final CastScreenKeep castScreenKeep = new CastScreenKeep();
    private volatile boolean crossAppFreeform;
    private volatile boolean centerNativeFreeform = true;

    @Override public void onSystemServerStarting(SystemServerStartingParam info) {
        if (!paused) {
            try { DockBridge.install(this,info.getClassLoader(),startup,"android"); } catch (RuntimeException | LinkageError e) { Firmware.log("Dock WMS "+e); }
            protection.install(info.getClassLoader());
            castScreenKeep.install(this,info.getClassLoader());
            try { CaptureOptions.install(this,info.getClassLoader(),startup); }
            catch (RuntimeException | LinkageError error) { Firmware.log("Capture options: "+error); }
        }
        GameRatio.installSystem(this,info.getClassLoader());
        ScreenHold screenHold = ScreenHold.install(this, info.getClassLoader());
        CrossAppFreeform.install(this, info.getClassLoader(), () -> crossAppFreeform,
                () -> centerNativeFreeform);
        try { cornerWindows.install(this,info.getClassLoader()); }
        catch (RuntimeException | LinkageError error) { Firmware.log("Corner window regions unavailable: "+error); }
        try { PillTouch.install(this,info); }
        catch (RuntimeException | LinkageError e) { Firmware.log("Pill observer unavailable: "+e); }
        Class<?> service = Firmware.type("com.android.server.input.InputManagerService",info.getClassLoader());
        Method displayId = Firmware.method(MotionEvent.class,"getDisplayId");
        motionDisplayId = displayId;
        filter = Firmware.optional(service, "filterInputEvent", InputEvent.class, int.class);
        try {
            installedInputFilter = service.getDeclaredField("mInputFilter");
            installedInputFilter.setAccessible(true);
        } catch (ReflectiveOperationException | RuntimeException error) {
            Firmware.log("mBack: input filter state unavailable: "+error);
        }
        hook(Firmware.method(service,"systemRunning")).intercept(chain -> {
            Object result = chain.proceed();
            context = (Context) Firmware.field(chain.getThisObject(), "mContext");
            HandlerThread thread = new HandlerThread("HyperBack");
            thread.start();
            worker = new Handler(thread.getLooper()) {
                @Override public void dispatchMessage(android.os.Message message) {
                    try { super.dispatchMessage(message); }
                    catch (RuntimeException | LinkageError error) {
                        Firmware.log("HyperBack worker error: " + error);
                    }
                }
            };
            inputManagerService = chain.getThisObject();
            worker.post(() -> DeveloperSwitch.register(context,worker));
            worker.post(() -> ChargingSwitch.register(context,worker));
            if (screenHold != null) worker.post(() -> screenHold.register(context, worker));
            worker.post(() -> initialize());
            return result;
        });
        if (filter == null) {
            Firmware.log("mBack: input filter callback unavailable");
            return;
        }
        try {
            hook(filter).setPriority(PRIORITY_HIGHEST).intercept(chain -> {
            if (screenHold != null && screenHold.needsInputFilter() && chain.getArg(0) instanceof MotionEvent touch
                    && touch.isFromSource(InputDevice.SOURCE_TOUCHSCREEN) && Integer.valueOf(0).equals(displayId.invoke(touch))
                    && screenHold.consumeDarkTouch(touch)) {
                touch.recycle();
                return false;
            }
            if (chain.getArg(0) instanceof MotionEvent motion && motion.isFromSource(InputDevice.SOURCE_TOUCHSCREEN)
                    && (down != null || (region != null && motion.getActionMasked() == MotionEvent.ACTION_DOWN))
                    && Integer.valueOf(0).equals(displayId.invoke(motion))) {
                synchronized (this) {
                    if (consume(chain.getThisObject(),motion,(int)chain.getArg(1))) {
                        motion.recycle();
                        return false;
                    }
                }
            }
            return chain.proceed();
            });
        } catch (RuntimeException | LinkageError error) {
            filter = null;
            Firmware.log("mBack: input filter hook unavailable: "+error);
        }
    }

    final CornerWindowRegions cornerWindows = new CornerWindowRegions();
    private volatile ThumbPalette thumbPalette;

    void onThumbPointer(MotionEvent event) {
        ThumbPalette palette = thumbPalette;
        if (palette != null && palette.configured()) palette.pointer(event);
    }

    private void initialize() {
        try {
            input = Firmware.call(Class.forName("android.hardware.input.InputManagerGlobal"), "getInstance");
            
            extras = new ExtraActions(context,worker);
            if (!originalGestureEngine && android.os.Build.VERSION.SDK_INT < 33) thumbPalette = new ThumbPalette(context,worker,(action,target,freeform) -> {
                if (context.getSystemService(KeyguardManager.class).isKeyguardLocked()) return;
                if (Bindings.needsTarget(action)) launchShortcut(action,target,freeform && (action == Bindings.APP || action == Bindings.APP_PAGE));
                else if (action >= Bindings.ALIPAY_SCAN && action <= Bindings.WECHAT_PAY) launchShortcut(action,"");
                else performAction(action);
            });
            ViewConfiguration config = ViewConfiguration.get(context);
            slop = config.getScaledTouchSlop();
            doubleSlop = config.getScaledDoubleTapSlop();
            ContentObserver observer = new ContentObserver(worker) {
                @Override public void onChange(boolean selfChange) { refresh(); }
            };
            context.getContentResolver().registerContentObserver(Config.URI, false, observer);
            context.getContentResolver().registerContentObserver(Settings.Secure.getUriFor("navigation_mode"), false, observer);
            context.getContentResolver().registerContentObserver(Settings.Global.getUriFor("force_fsg_nav_bar"), false, observer);
            context.getSystemService(DisplayManager.class).registerDisplayListener(new DisplayManager.DisplayListener() {
                public void onDisplayAdded(int id) { if (id == 0) refresh(); }
                public void onDisplayRemoved(int id) { if (id == 0) refresh(); }
                private int previousState = -1, previousRotation = -1;
                public void onDisplayChanged(int id) {
                    if (id != 0) return;
                    Display display = context.getSystemService(DisplayManager.class).getDisplay(id);
                    if (display == null) return;
                    int state = display.getState(), rotation = display.getRotation();
                    if (state == previousState && rotation == previousRotation) return;
                    previousState = state;
                    previousRotation = rotation;
                    refresh();
                }
            }, worker);
            android.content.IntentFilter changes = new android.content.IntentFilter();
            for (String action : new String[]{android.content.Intent.ACTION_USER_PRESENT,
                    android.content.Intent.ACTION_USER_UNLOCKED, android.content.Intent.ACTION_SCREEN_OFF,
                    android.content.Intent.ACTION_SCREEN_ON, android.content.Intent.ACTION_CONFIGURATION_CHANGED,
                    android.content.Intent.ACTION_BOOT_COMPLETED}) changes.addAction(action);
            context.registerReceiver(new android.content.BroadcastReceiver() {
                @Override public void onReceive(Context ctx, android.content.Intent intent) { worker.post(Module.this::refresh); }
            }, changes);
            context.registerReceiver(new android.content.BroadcastReceiver() {
                @Override public void onReceive(Context c, android.content.Intent intent) {
                    cornerSide = intent.getIntExtra("side",0);
                    cornerScale = Math.max(.55f,Math.min(1f,intent.getFloatExtra("scale",1f)));
                    refresh();
                }
            },new android.content.IntentFilter(Config.CORNER_BOUNDS),
                    "android.permission.STATUS_BAR_SERVICE",worker,Context.RECEIVER_EXPORTED);
            refresh();
        } catch (Throwable error) { Firmware.log("HyperBack initialization: " + error); }
    }

    private final Runnable retryRefresh = this::refresh;
    private int configRetries;
    private void retrySettings() {
        if (++configRetries <= 6) worker.postDelayed(retryRefresh, 250L << (configRetries - 1));
    }
    private void refresh() {
        worker.removeCallbacks(retryRefresh);
        try {
            android.os.Bundle result = context.getContentResolver().call(Config.URI, "read", null, null);
            protection.configure(paused?null:result);
            castScreenKeep.configure(context,!paused && result != null && result.getBoolean(CastScreenKeep.ENABLED));
            crossAppFreeform = result != null && result.getBoolean(CrossAppFreeform.ENABLED);
            centerNativeFreeform = result != null && result.getBoolean(
                    com.leaf.hyperdragshare.gestures.xposed.CenteredFreeformOptions.ENABLED);
            if (result == null) {
                cornerWindows.configure(0,0,0,0,0);
                if (thumbPalette != null) thumbPalette.configure(0,0,0,null,null,null,0,0,0,false,0);
                retrySettings();
                return;
            }
            configRetries = 0;
            boolean torch = false;
            for (int code : result.getIntArray("keys")) if (code == Bindings.TORCH) torch = true;
            if (thumbPalette != null && result.getIntArray("thumb_slots") != null)
                for (int index : result.getIntArray("thumb_slots"))
                    if (index >= 0 && index < Bindings.KEYS.length && Bindings.KEYS[index] == Bindings.TORCH) torch = true;
            extras.monitorTorch(torch && (result.getBoolean("tap") || result.containsKey("thumb_slots")));
            Display display = context.getSystemService(DisplayManager.class).getDisplay(0);
            boolean interactive = display != null && display.getState() == Display.STATE_ON
                    && display.getRotation() == 0 && !context.getSystemService(KeyguardManager.class).isKeyguardLocked();
            Point size = new Point();
            if (interactive) display.getRealSize(size);
            float density = context.getResources().getDisplayMetrics().density;
            boolean crop = interactive && cornerSide == 0;
            int backCut = crop ? result.getInt(CornerRanges.BACK) : 0;
            int bottomCut = crop ? result.getInt(CornerRanges.BOTTOM) : 0;
            cornerWindows.configure(size.x,size.y,density,backCut,bottomCut);
            if (thumbPalette != null) {
                int[] slots = !originalGestureEngine && interactive && cornerSide == 0 ? result.getIntArray("thumb_slots") : null;
                thumbPalette.configure(size.x,size.y,density,slots,result.getStringArray("thumb_targets"),
                        result.getStringArray("thumb_names"),backCut,bottomCut,result.getInt("thumb_sides"),
                        result.getBoolean(ThumbPalette.AVOID_GAMES),result.getInt("thumb_windows"));
            }
            if (!interactive ||
                    Settings.Global.getInt(context.getContentResolver(), "force_fsg_nav_bar",
                            Settings.Secure.getInt(context.getContentResolver(), "navigation_mode", 0) == 2 ? 1 : 0) != 1) { deactivate(); return; }
            if (!result.getBoolean("tap") && !result.getBoolean("cornerRegions")) { deactivate(); return; }
            mbackHaptic = result.getBoolean("mback_haptic");
            float scale = cornerSide == 0 ? 1f : cornerScale;
            float center = size.x * (cornerSide == 1 ? scale*.5f : cornerSide == 2 ? 1-scale*.5f : .5f);
            Region bottom = new Region(center,55*density*scale,size.y-16*density*scale,size.y,
                    size.y-40*density*scale,Math.max(slop,9*density*scale),size.y-22*density*scale);
            int[] configured = result.getIntArray("keys");
            if (configured == null || configured.length != 3*Bindings.COUNT) return;
            synchronized (this) {
                clearPointerTaps();
                configuredKeys = configured;
                keys = configured.clone();
                apps = result.getStringArray("apps");
                for (int i = 0; i < keys.length; i++)
                    if (Bindings.needsTarget(keys[i])) keys[i] = -100-i;
                expanded = result.getBoolean("regions");
                cornerExpanded = result.getBoolean("cornerRegions");
                region = bottom;
            }
            
        } catch (RuntimeException error) { retrySettings(); Firmware.log("HyperBack settings: " + error); }
    }

    private void deactivate() {
        synchronized (this) {
            region = null;
            clearPending();
            clearPointerTaps();
            worker.removeCallbacks(longPress);
            if (down != null) {
                cancelNativeHold();
                finish();
            }
        }
    }

    private boolean usePointerFallback() {
        Object service = inputManagerService;
        if (service == null) return false;
        if (filter == null) return true;
        if (installedInputFilter == null) return false;
        try { return installedInputFilter.get(service) == null; }
        catch (IllegalAccessException ignored) { return false; }
    }

    private final Runnable pointerSingleTap = () -> {
        synchronized (this) { dispatchPointer(pointerTap.takePending()); }
    };

    private void clearPointerTaps() {
        pointerTap.clear();
        worker.removeCallbacks(pointerSingleTap);
    }

    private void dispatchPointer(int key) {
        if (key == 0 || key == Bindings.SYSTEM || key == Bindings.PTT) return;
        Region target = region;
        worker.post(() -> {
            if (target != null && region == target && usePointerFallback()
                    && !context.getSystemService(KeyguardManager.class).isKeyguardLocked())
                sendKey(key);
        });
    }

    void onPointer(MotionEvent event,Object wmInternal,Method imeHeight) {
        Region current = region;
        // HyperOS may replay a bottom-bar tap into the foreground app with a virtual device ID.
        if (current == null || event.getDeviceId() < 0
                || !event.isFromSource(InputDevice.SOURCE_TOUCHSCREEN) || !usePointerFallback()) return;
        int action = event.getActionMasked();
        float x = event.getRawX(), y = event.getRawY();
        if (action != MotionEvent.ACTION_DOWN) {
            synchronized (this) {
                if (!pointerTap.matches(event.getDeviceId(),event.getDownTime())) return;
            }
        }
        if (action == MotionEvent.ACTION_DOWN && (Math.abs(x-current.center)>current.halfWidth
                || y<current.pointerTop || y>=current.bottom)) return;
        try {
            if (!Integer.valueOf(Display.DEFAULT_DISPLAY).equals(motionDisplayId.invoke(event))) return;
            if (action == MotionEvent.ACTION_DOWN || action == MotionEvent.ACTION_UP) {
                if (!Integer.valueOf(0).equals(imeHeight.invoke(wmInternal,Display.DEFAULT_DISPLAY))) {
                    synchronized (this) { clearPointerTaps(); }
                    return;
                }
            }
        } catch (ReflectiveOperationException | RuntimeException ignored) { return; }
        synchronized (this) {
            if (region != current || !usePointerFallback()) {
                if (pointerTap.active()) clearPointerTaps();
                return;
            }
            if (action == MotionEvent.ACTION_DOWN) {
                if (pointerTap.repeatsStart(event.getDeviceId(),event.getDownTime())) {
                    pointerTap.resumeRedirect(event.getDeviceId(),event.getDownTime(),x,y,SystemClock.uptimeMillis());
                    return;
                }
                int touched = Math.min(2,Math.max(0,(int)((x-current.center+current.halfWidth)*3/(2*current.halfWidth))));
                int selected = expanded ? touched : 1;
                int base = selected*Bindings.COUNT;
                worker.removeCallbacks(pointerSingleTap);
                dispatchPointer(pointerTap.start(event.getDeviceId(),event.getDownTime(),x,y,selected,
                        keys[base+Bindings.TAP],keys[base+Bindings.DOUBLE],keys[base+Bindings.HOLD],DOUBLE_MS,doubleSlop));
                if (!reportedPointerFallback) {
                    reportedPointerFallback = true;
                    worker.post(() -> Firmware.log("mBack: using pointer fallback"));
                }
                return;
            }
            if (!pointerTap.matches(event.getDeviceId(),event.getDownTime())) return;
            if (event.getPointerCount() != 1) {
                pointerTap.cancel();
                return;
            }
            if (action == MotionEvent.ACTION_CANCEL) {
                pointerTap.cancelForRedirect(event.getEventTime(),SystemClock.uptimeMillis());
                return;
            }
            for (int i = 0; i < event.getHistorySize(); i++) {
                pointerTap.move(x+event.getHistoricalX(i)-event.getX(),y+event.getHistoricalY(i)-event.getY(),slop);
            }
            pointerTap.move(x,y,slop);
            if (action == MotionEvent.ACTION_UP) {
                dispatchPointer(pointerTap.release(event.getEventTime(),ViewConfiguration.getLongPressTimeout()));
                if (pointerTap.hasPending()) worker.postAtTime(pointerSingleTap,event.getEventTime()+DOUBLE_MS);
            }
        }
    }

    private boolean consume(Object service, MotionEvent event, int flags) {
        int action = event.getActionMasked();
        if (action == MotionEvent.ACTION_DOWN) {
            if (down != null) {
                if (down.getDeviceId() != event.getDeviceId()) return false;
                cancelNativeHold();
                finish();
            }
            Region current = region;
            float x = event.getRawX(), y = event.getRawY();
            if (current == null || Math.abs(x-current.center)>current.halfWidth || y<current.swipeTop
                    || y>=current.bottom || usePointerFallback()) return false;
            clearPointerTaps();
            int touchedZone = Math.min(2,Math.max(0,(int)((x-current.center+current.halfWidth)*3/(2*current.halfWidth))));
            int selectedZone = expanded ? touchedZone : 1;
            int base = selectedZone*Bindings.COUNT;
            int selectedSwipe = cornerExpanded && cornerSide==0 ? keys[touchedZone*Bindings.COUNT+Bindings.SWIPE_DOWN] : Bindings.SYSTEM;
            boolean aboveBar = !current.contains(x,y);
            if (aboveBar && (selectedSwipe==Bindings.SYSTEM || cornerSide!=0)) return false;
            boolean nativeTaps = keys[base+Bindings.TAP]==Bindings.SYSTEM && keys[base+Bindings.DOUBLE]==Bindings.SYSTEM
                    && keys[base+Bindings.HOLD]==Bindings.SYSTEM;
            if (nativeTaps && selectedSwipe==Bindings.SYSTEM) return false;

            zone = selectedZone;
            tapKey = keys[base+Bindings.TAP];
            doubleKey = keys[base+Bindings.DOUBLE];
            holdKey = keys[base+Bindings.HOLD];
            swipeKey = cornerSide==0 ? selectedSwipe : Bindings.SYSTEM;
            swipeOnly = aboveBar || nativeTaps;
            swiped = false;
            second = !swipeOnly && doubleKey!=0 && pending && pendingZone==zone
                    && event.getEventTime()-firstUp<=DOUBLE_MS && Math.hypot(x-firstX,y-firstY)<=doubleSlop;
            if (second) {
                firstNative = pendingNative;
                pendingNative = null;
            } else if (pending) {
                flushPending();
            }
            clearPending();
            held = false;
            inputService = service;
            downFlags = flags;
            down = MotionEvent.obtain(event);
            visualDown = !swipeOnly;
            if (visualDown) visualPress(true);
            worker.postAtTime(swipeOnly ? releaseSwipeCandidate : longPress,
                    event.getDownTime()+ViewConfiguration.getLongPressTimeout());
            return true;
        }
        if (down == null || down.getDeviceId() != event.getDeviceId()
                || down.getDownTime() != event.getDownTime()) return false;
        if (nativeHold) {
            if (action==MotionEvent.ACTION_UP || action==MotionEvent.ACTION_CANCEL) finish();
            return false;
        }
        if (action == MotionEvent.ACTION_CANCEL) { finish(); return true; }
        if (!held && !swiped) {
            Region current = region;
            float dx=event.getRawX()-down.getRawX(), dy=event.getRawY()-down.getRawY();
            boolean candidate = current!=null && swipeKey!=Bindings.SYSTEM && dy>0
                    && dy>=Math.abs(dx)*1.35f && event.getPointerCount()==1;
            if (candidate && dy>=current.swipeDistance) {
                swiped = true;
                worker.removeCallbacks(longPress);
                worker.removeCallbacks(releaseSwipeCandidate);
            } else if (current==null || action==MotionEvent.ACTION_POINTER_DOWN
                    || (moved(event) && (!candidate || action==MotionEvent.ACTION_UP))
                    || (swipeOnly && action==MotionEvent.ACTION_UP)) {
                forwardDown();
                finish();
                return false;
            }
        }
        if (swiped && action==MotionEvent.ACTION_POINTER_DOWN) swipeKey=0;
        if (recording && (action == MotionEvent.ACTION_POINTER_DOWN || moved(event))) endRecording(false);
        if (action == MotionEvent.ACTION_UP) {
            endRecording(!moved(event));
            if (swiped && event.getPointerCount()==1) dispatch(swipeKey,false);
            else if (!held && region != null) {
                if (event.getEventTime()-down.getDownTime()>=ViewConfiguration.getLongPressTimeout()) {
                    complete(holdKey,event,null);
                } else if (second) {
                    complete(doubleKey,event,firstNative);
                } else if (doubleKey==0) {
                    complete(tapKey,event,null);
                } else {
                    firstX = down.getRawX();
                    firstY = down.getRawY();
                    firstUp = event.getEventTime();
                    pendingZone = zone;
                    pendingKey = tapKey;
                    pending = true;
                    if (tapKey==Bindings.SYSTEM || doubleKey==Bindings.SYSTEM) pendingNative = capture(event);
                    worker.postAtTime(singleTap,firstUp+DOUBLE_MS);
                }
            }
            finish();
        }
        return true;
    }

    private NativeTap capture(MotionEvent up) {
        return new NativeTap(inputService,downFlags,MotionEvent.obtainNoHistory(down),MotionEvent.obtainNoHistory(up));
    }

    private record NativeTap(Object service,int flags,MotionEvent down,MotionEvent up) {
        void discard() { down.recycle(); up.recycle(); }
    }

    private void forward(Object service, MotionEvent event, int flags) {
        try {
            getInvoker(filter).setType(Invoker.Type.ORIGIN).invoke(service,event,flags);
        } catch (Throwable error) {
            Firmware.log("HyperBack native gesture: "+error);
        }
    }

    private void forwardDown() {
        forward(inputService,MotionEvent.obtainNoHistory(down),downFlags);
    }

    private void replay(NativeTap tap) {
        forward(tap.service,tap.down,tap.flags);
        forward(tap.service,tap.up,tap.flags);
    }

    private void complete(int key,MotionEvent up,NativeTap first) {
        if (key != Bindings.SYSTEM) { dispatch(key); return; }
        NativeTap current = capture(up);
        if (first != null) firstNative = null;
        worker.post(() -> {
            if (first != null) replay(first);
            replay(current);
        });
    }

    private void flushPending() {
        if (!pending) return;
        if (pendingKey==Bindings.SYSTEM && pendingNative!=null) {
            NativeTap tap=pendingNative;
            pendingNative=null;
            worker.post(() -> replay(tap));
        } else {
            dispatch(pendingKey);
        }
        clearPending();
    }

    private void cancelNativeHold() {
        if (!nativeHold) return;
        MotionEvent cancel=MotionEvent.obtainNoHistory(down);
        cancel.setAction(MotionEvent.ACTION_CANCEL);
        forward(inputService,cancel,downFlags);
    }

    private final Runnable releaseSwipeCandidate = () -> {
        synchronized (this) {
            if (down==null || !swipeOnly || swiped) return;
            forwardDown();
            nativeHold=true;
        }
    };

    private void visualPress(boolean pressed) {
        if (context == null) return;
        worker.post(() -> context.sendBroadcast(new android.content.Intent("dev.hyperback.gestures.TOUCH")
                .setPackage("com.android.systemui").putExtra("pressed",pressed).putExtra("bar",true)
                .addFlags(android.content.Intent.FLAG_RECEIVER_FOREGROUND),"android.permission.STATUS_BAR_SERVICE"));
    }
    private void endRecording(boolean commit) {
        if (!recording) return;
        recording = false;
        worker.post(() -> voice.end(context,commit));
    }
    private boolean moved(MotionEvent event) {
        float dx = event.getRawX() - down.getRawX(), dy = event.getRawY() - down.getRawY();
        if (Math.hypot(dx, dy) > slop) return true;
        for (int i = 0; i < event.getHistorySize(); i++) {
            if (Math.hypot(dx + event.getHistoricalX(i) - event.getX(),
                    dy + event.getHistoricalY(i) - event.getY()) > slop) return true;
        }
        return false;
    }

    private final Runnable singleTap = () -> {
        synchronized (this) {
            flushPending();
        }
    };
    private final Runnable longPress = () -> {
        synchronized (this) {
            if (down == null || region == null || held || swiped || swipeOnly) return;
            held = true;
            if (holdKey == Bindings.SYSTEM) {
                forwardDown();
                nativeHold = true;
                return;
            }
            if (holdKey == Bindings.PTT) {
                recording = true;
                long id = down.getDownTime();
                worker.post(() -> { mbackTick(); voice.begin(context,worker,id); });
                return;
            }
            dispatch(holdKey);
        }
    };
    private void finish() {
        endRecording(false);
        if (visualDown) visualPress(false);
        nativeHold = false;
        if (firstNative != null) {
            firstNative.discard();
            firstNative = null;
        }
        down.recycle();
        down = null;
        worker.removeCallbacks(longPress);
        worker.removeCallbacks(releaseSwipeCandidate);
    }
    private void clearPending() {
        pending = false;
        if (pendingNative != null) {
            pendingNative.discard();
            pendingNative = null;
        }
        worker.removeCallbacks(singleTap);
    }
    private void dispatch(int code) { dispatch(code,true); }
    private void dispatch(int code,boolean mback) {
        if (code == 0 || code == Bindings.SYSTEM || code == Bindings.PTT) return;
        worker.post(() -> { if (region != null) performAction(code,mback); });
    }
    private void sendKey(int code) {
        if (region != null) performAction(code,true);
    }
    private void mbackTick() {
        if (!mbackHaptic) return;
        try {
            android.os.Vibrator v = android.os.Build.VERSION.SDK_INT >= 31
                    ? context.getSystemService(android.os.VibratorManager.class).getDefaultVibrator()
                    : context.getSystemService(android.os.Vibrator.class);
            if (v != null) v.vibrate(android.os.VibrationEffect.createPredefined(android.os.VibrationEffect.EFFECT_TICK));
        } catch (RuntimeException e) { Firmware.log("mBack haptic: "+e); }
    }

    private void performAction(int code) { performAction(code,false); }
    private void performAction(int code,boolean mback) {
        try {
            if (code <= -100 && code >= -100-(3*Bindings.COUNT-1)) {
                int slot = -100-code;
                if (apps == null || apps[slot].isEmpty()) return;
                if (mback) mbackTick();
                if (configuredKeys[slot] != Bindings.APP) {
                    launchShortcut(configuredKeys[slot],apps[slot]);
                    return;
                }
                android.content.Intent launch = context.getPackageManager().getLaunchIntentForPackage(apps[slot]);
                if (launch != null) context.startActivity(launch.addFlags(android.content.Intent.FLAG_ACTIVITY_NEW_TASK));
                return;
            }
            if (mback) mbackTick();
            if (code >= Bindings.ALIPAY_SCAN && code <= Bindings.WECHAT_PAY) {
                launchShortcut(code,"");
                return;
            }
            if (code == Bindings.ASSIST) {
                context.startService(new android.content.Intent(android.content.Intent.ACTION_ASSIST)
                        .setComponent(VoiceBridge.SERVICE).putExtra("dev.hyperback.gestures.EXPLICIT_ASSIST",true).putExtra("voice_assist_start_from_key","double_click_fullscreen_gesture_line"));
                return;
            }
            if (code == Bindings.LOCK) {
                if (!mback) try {
                    android.os.Vibrator vibrator = context.getSystemService(android.os.VibratorManager.class).getDefaultVibrator();
                    vibrator.vibrate(android.os.VibrationEffect.createPredefined(android.os.VibrationEffect.EFFECT_CLICK),
                            android.os.VibrationAttributes.createForUsage(android.os.VibrationAttributes.USAGE_TOUCH));
                } catch (RuntimeException e) { Firmware.log("Lock haptic: "+e); }
                worker.postDelayed(() -> {
                    try {
                        Object wm = Firmware.call(Firmware.type("android.view.WindowManagerGlobal",null),"getWindowManagerService");
                        Firmware.call(wm,"lockNow",new Class<?>[]{android.os.Bundle.class},(Object)null);
                        Firmware.call(context.getSystemService(android.os.PowerManager.class),"goToSleep",
                                new Class<?>[]{long.class},SystemClock.uptimeMillis());
                    } catch (RuntimeException e) { Firmware.log("Lock action: "+e); }
                },45);
                return;
            }
            if (code == Bindings.LEFT_CORNER || code == Bindings.RIGHT_CORNER || code == Bindings.ONE_HAND) {
                int mode = code==Bindings.LEFT_CORNER ? 1 : code==Bindings.RIGHT_CORNER ? 2 : 5;
                context.sendBroadcast(new android.content.Intent("dev.hyperback.gestures.CORNER")
                        .setPackage("com.android.systemui").putExtra("mode",mode));
                return;
            }
            if (code == Bindings.TORCH) { extras.torch(); return; }
            if (code == Bindings.NOTIFICATIONS || code == Bindings.QUICK_SETTINGS) {
                Object bar = context.getSystemService("statusbar");
                if (code == Bindings.NOTIFICATIONS) Firmware.call(bar, "expandNotificationsPanel");
                else Firmware.call(bar, "expandSettingsPanel", new Class<?>[]{String.class}, (Object)null);
                return;
            }
            long now = SystemClock.uptimeMillis();
            for (int action : new int[]{KeyEvent.ACTION_DOWN, KeyEvent.ACTION_UP}) {
                KeyEvent event = new KeyEvent(now, now, action, code, 0, 0, -1, 0,
                        KeyEvent.FLAG_FROM_SYSTEM, InputDevice.SOURCE_KEYBOARD);
                if (!Boolean.TRUE.equals(Firmware.call(input, "injectInputEvent", new Class<?>[]{InputEvent.class,int.class},event,0)))
                    Firmware.log("HyperBack key rejected: " + code);
            }
        } catch (Throwable error) { Firmware.log("HyperBack action: " + error); }
    }

    private void launchShortcut(int action,String target) { launchShortcut(action,target,false); }

    private void launchShortcut(int action,String target,boolean freeform) {
        if (context.getSystemService(KeyguardManager.class).isKeyguardLocked()) return;
        try {
            Class<?> userHandle = android.os.UserHandle.class;
            Object currentUser = userHandle.getField("CURRENT").get(null);
            Firmware.call(context,"startActivityAsUser",
                    new Class<?>[]{android.content.Intent.class,userHandle},
                    ShortcutLaunchActivity.intent(action,target,freeform),currentUser);
        } catch (ReflectiveOperationException | RuntimeException error) {
            Firmware.log("HyperBack: shortcut dispatch failed · action "+action+" · "+error.getClass().getSimpleName());
        }
    }
}
