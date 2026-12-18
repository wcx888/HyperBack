package dev.hyperback.gestures;

import android.animation.ValueAnimator;
import android.app.ActivityManager;
import android.content.*;
import android.database.ContentObserver;
import android.graphics.Canvas;
import android.os.*;
import android.view.View;
import java.lang.ref.WeakReference;
import java.util.List;

final class PillAppearance {
    private final Handler main = new Handler(Looper.getMainLooper());
    private Handler background;
    private Context context;
    private WeakReference<View> handle = new WeakReference<>(null);
    private float opacity = 1;
    private boolean enabled, home, onlyBar, hidden;
    private ComponentName lastActivity;
    private float animationTarget = 1;
    private ValueAnimator animation;
    private java.lang.reflect.Method nativePress;
    private Object taskService;
    private android.app.TaskStackListener taskListener;
    private View pressedView;
    private final Runnable hide = () -> fade(0);

    void install(Module module,ClassLoader loader) {
        Class<?> type = Firmware.type("com.android.systemui.navigationbar.gestural.NavigationHandle", loader);
        module.hook(Firmware.method(android.app.Instrumentation.class,"callApplicationOnCreate",android.app.Application.class)).intercept(chain -> {
            Object result = chain.proceed();
            if (context == null) start((Context)chain.getArg(0));
            return result;
        });
        module.hook(Firmware.method(type,"onDraw",Canvas.class)).intercept(chain -> {
                View view = (View)chain.getThisObject();
                if (view.getDisplay() == null || view.getDisplay().getDisplayId() != 0) return chain.proceed();
                if (handle.get() != view) {
                    handle = new WeakReference<>(view);
                    nativePress = Firmware.optional(view.getClass(),"animateLongPress",boolean.class, boolean.class,long.class);
                    if (nativePress == null) nativePress = Firmware.optional(type,"animateLongPress",boolean.class,boolean.class,long.class);
                }
                if (context == null) start(view.getContext().getApplicationContext());
                if (hidden) return null;
                float visibleAlpha = enabled ? opacity : 1f;
                if (visibleAlpha <= .001f) return null;
                Canvas canvas = (Canvas)chain.getArg(0);
                if (visibleAlpha >= .999f) return chain.proceed();
                int layer = canvas.saveLayerAlpha(0,0,view.getWidth(),view.getHeight(),Math.round(visibleAlpha*255));
                try { return chain.proceed(); }
                finally { canvas.restoreToCount(layer); }
        });
    }

    private void start(Context app) {
        context = app;
        HandlerThread thread = new HandlerThread("HyperBackAppearance");
        thread.start();
        background = new Handler(thread.getLooper());
        Runnable load = new Runnable() {
            int retries;
            public void run() {
            try {
                Bundle b = context.getContentResolver().call(Config.URI,"visual",null,null);
                if (b == null) throw new IllegalStateException("Config unavailable");
                retries = 0;
                boolean alwaysHidden = b.getBoolean("hidden");
                boolean on = !alwaysHidden && b.getBoolean("active");
                boolean full = on && b.getBoolean("onlyBar");
                main.post(() -> {
                    if (enabled == on && onlyBar == full && hidden == alwaysHidden) return;
                    hidden = alwaysHidden;
                    lastActivity = null;
                    View pill = handle.get();
                    if (pill != null) pill.invalidate();
                    enabled = on;
                    onlyBar = full;
                    home = false;
                    main.removeCallbacks(hide);
                    if (!enabled) {
                        if (animation != null) animation.cancel();
                        animation = null;
                        opacity = 1f;
                        animationTarget = 1f;
                        return;
                    }
                    fade(full ? 0 : 1);
                    if (!full) main.postDelayed(hide,3000);
                });
                watchTasks(on);
                background.removeCallbacks(checkHome);
                if (on) background.post(checkHome);
            } catch (RuntimeException e) {
                if (++retries <= 6) background.postDelayed(this, 250L << (retries - 1));
                Firmware.log("HyperBack appearance: "+e);
            }
            }
        };
        context.getContentResolver().registerContentObserver(Config.URI,false,new ContentObserver(background) {
            @Override public void onChange(boolean change) { load.run(); }
        });
        context.registerReceiver(new BroadcastReceiver() {
            @Override public void onReceive(Context c,Intent i) { background.post(load); }
        },new IntentFilter(Intent.ACTION_USER_UNLOCKED),null,background);
        context.registerReceiver(new BroadcastReceiver() {
            @Override public void onReceive(Context c,Intent intent) {
                if (intent.hasExtra("pressed")) {
                    boolean pressed = intent.getBooleanExtra("pressed",false);
                    press(pressed);
                    if (pressed && enabled) reveal();
                    return;
                }
                boolean bar = intent.getBooleanExtra("bar",false);
                if (!enabled || (!bar && (onlyBar || home))) return;
                reveal();
            }
        },new IntentFilter("dev.hyperback.gestures.TOUCH"),"android.permission.DUMP",main,Context.RECEIVER_EXPORTED);
        background.post(load);
    }

    private final Runnable checkHome = new Runnable() {
        @Override public void run() {
            try {
                List<ActivityManager.RunningTaskInfo> tasks = context.getSystemService(ActivityManager.class).getRunningTasks(1);
                if (!tasks.isEmpty() && tasks.get(0).topActivity != null) {
                    Intent intent = new Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_HOME);
                    android.content.pm.ResolveInfo launcher = context.getPackageManager().resolveActivity(intent,0);
                    boolean atHome = launcher != null && launcher.activityInfo.packageName.equals(tasks.get(0).topActivity.getPackageName());
                    main.post(() -> {
                        if (!enabled) return;
                        ComponentName top = tasks.get(0).topActivity;
                        if (onlyBar ? lastActivity != null && top.getPackageName().equals(lastActivity.getPackageName()) : home == atHome) return;
                        lastActivity = top;
                        home = atHome;
                        if (home) { main.removeCallbacks(hide); fade(0); } else reveal();
                    });
                }
            } catch (RuntimeException ignored) { }

        }
    };

    private void press(boolean pressed) {
        View v = pressed ? handle.get() : pressedView;
        if (v == null) return;
        pressedView = pressed ? v : null;
        try {
            if (nativePress != null && nativePress.getDeclaringClass().isInstance(v))
                nativePress.invoke(v,pressed,true,pressed ? 110L : 180L);
            else v.setPressed(pressed);
        } catch (ReflectiveOperationException | RuntimeException e) { nativePress = null; v.setPressed(pressed); }
    }

    private void watchTasks(boolean on) {
        try {
            if (on && taskListener == null) {
                taskService = Firmware.call(Class.forName("android.app.ActivityTaskManager"),"getService");
                android.app.TaskStackListener listener = new android.app.TaskStackListener() {
                    @Override public void onTaskStackChanged() {
                        background.removeCallbacks(checkHome);
                        background.postDelayed(checkHome,100);
                    }
                };
                Firmware.call(taskService,"registerTaskStackListener",new Class<?>[]{Firmware.type("android.app.ITaskStackListener",null)},listener);
                taskListener = listener;
            } else if (!on && taskListener != null) {
                Firmware.call(taskService,"unregisterTaskStackListener",new Class<?>[]{Firmware.type("android.app.ITaskStackListener",null)},taskListener);
                taskListener = null;
            }
        } catch (Throwable error) { Firmware.log("HyperBack task notifications: "+error); }
    }

    private void reveal() {
        fade(1);
        main.removeCallbacks(hide);
        main.postDelayed(hide, onlyBar ? 2000 : home ? 700 : 3000);
    }
    private void fade(float target) {
        if (target == animationTarget && animation != null && animation.isRunning()) return;
        animationTarget = target;
        if (animation != null) animation.cancel();
        if (opacity == target) return;
        animation = ValueAnimator.ofFloat(opacity,target);
        animation.setDuration(Math.max(1, Math.round(Math.abs(target - opacity) * (target == 0 ? 260 : 90))));
        animation.setInterpolator(new android.view.animation.DecelerateInterpolator());
        animation.addUpdateListener(a -> {
            opacity = (float)a.getAnimatedValue();
            View view = handle.get();
            if (view != null) view.invalidate();
        });
        animation.start();
    }
}
