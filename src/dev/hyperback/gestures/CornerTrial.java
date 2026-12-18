package dev.hyperback.gestures;

import android.content.*;
import android.os.*;
import android.view.SurfaceControl;
import java.lang.reflect.Method;
import java.util.Collections;
import java.util.Map;
import java.util.WeakHashMap;

final class CornerTrial {
    private static final String SHELL = "com.android.wm.shell.onehanded.";
    private volatile float cornerScale = Config.DEFAULT_CORNER_SIZE/100f;
    private volatile Object controller;
    private volatile String status = "正在核对窗口管理接口";
    private volatile int requestedSide;
    private volatile long requestUntil;
    private static final int NATIVE_REQUEST = -1;
    private volatile Geometry geometry;
    private volatile int officialSide;
    private volatile boolean cornerPaused;
    private volatile int lastExitReason = -1;
    private volatile int blockedImeExits, blockedLauncherExits;
    private boolean startedAbove;
    private Context systemUi;

    private void publishSide(int side) {
        Context context = systemUi;
        if (context == null) return;
        Geometry active = geometry;
        float scale = side == 0 || active == null ? 1f : active.scale;
        ui.post(() -> context.sendBroadcast(new Intent(Config.CORNER_BOUNDS)
                .setPackage("android").putExtra("side",side).putExtra("scale",scale)));
    }

    private float downX, downY;
    private volatile float pillInset;
    private final java.util.Map<android.view.View,float[]> pills = new java.util.WeakHashMap<>();
    private final android.os.Handler ui = new android.os.Handler(android.os.Looper.getMainLooper());
    private final Runnable updatePills = () -> {
        Geometry active = geometry;
        float inset = active == null ? 0 : pillInset;
        for (var entry : pills.entrySet()) {
            android.view.View view = entry.getKey();
            float[] original = entry.getValue();
            if (!view.isAttachedToWindow() && inset != 0) continue;
            view.setScaleX(original[0]*(1-inset));
            view.setScaleY(original[1]*(1-inset));
            view.setTranslationX(original[2]+(active == null ? 0 :
                    (active.side == 2 ? 1 : -1)*active.width*inset/2));
        }

    };
    private volatile boolean tutorialFillSuppressed;
    private final Map<SurfaceControl,Boolean> transformed =
            Collections.synchronizedMap(new WeakHashMap<>());

    private record Geometry(int width, int height, int offset, int side, float scale) {
        float shrink() { return 1-scale; }
    }

    void install(Module module, ClassLoader loader) {
        Class<?> instrumentation = android.app.Instrumentation.class;
        module.hook(Firmware.method(instrumentation,"callApplicationOnCreate",android.app.Application.class))
                .intercept(chain -> {
            Context context = (Context)chain.getArg(0);
            systemUi = context;
            publishSide(0);
            loadSide(context);
            context.getContentResolver().registerContentObserver(Config.URI,false,new android.database.ContentObserver(ui) {
                @Override public void onChange(boolean selfChange) { loadSide(context); }
            });
            context.registerReceiver(new BroadcastReceiver() {
                @Override public void onReceive(Context c, Intent intent) {
                    int command = intent.getIntExtra("mode",-1);
                    if (command == 10) {
                        loadSide(c);
                        return;
                    }
                    if (cornerPaused && command > 0) return;
                    if (command == 3 || command == 4) {
                        int mode = geometry == null ? command-2 : 0;
                        try { Firmware.call(c.getSystemService("statusbar"),"collapsePanels"); }
                        catch (RuntimeException ignored) {}
                        ui.postDelayed(() -> {
                            Object target = controller;
                            if (target == null || (cornerPaused && mode!=0) || !status.equals("接口匹配")) return;
                            try {
                                if (mode == 0) Firmware.call(target,"stopOneHanded");
                                else if (geometry == null) {
                                    tutorialFillSuppressed = false;
                                    requestUntil = SystemClock.uptimeMillis()+1000;
                                    requestedSide = mode;
                                    Firmware.call(target,"startOneHanded");
                                }
                            } catch (RuntimeException e) {
                                requestedSide = 0;
                                Firmware.log("Corner tile: "+e);
                            }
                        },350);
                        return;
                    }
                    Object current = controller;
                    String outcome = command < 0 ? "状态查询" : "请求已提交，稍后点查看小屏兼容性复查";
                    if (command >= 0 && current != null && status.equals("接口匹配")) {
                        try {
                            if (command == 0) {
                                requestedSide = 0;
                                Firmware.call(current,"stopOneHanded");
                            } else if (geometry == null && (command == 1 || command == 2 || command == 5)) {
                                requestUntil = SystemClock.uptimeMillis()+1000;
                                tutorialFillSuppressed = false;
                                requestedSide = command == 5 ? NATIVE_REQUEST : command;
                                Firmware.call(current,"startOneHanded");
                            } else outcome = "请先退出当前小屏。";
                        } catch (RuntimeException e) {
                            requestedSide = 0;
                            outcome = "调用失败 " + e.getClass().getSimpleName();
                        }
                    }
                    Geometry active = geometry;
                    setResultData("角落小屏 / " + Build.VERSION.INCREMENTAL
                            + "\n系统界面已响应 / " + status
                            + "\n系统控制器 " + (current == null ? "未就绪" : "已连接")
                            + "\n实验变换 " + (active == null ? "未观察到" : active.side == 1 ? "左下" : "右下")
                            + "\n官方手势 " + (officialSide == 0 ? "系统下移" : officialSide == 1 ? "左下" : "右下")
                            + "\n最近退出原因码 " + lastExitReason
                            + "\n已拦截退出：键盘 " + blockedImeExits + "，桌面手势 " + blockedLauncherExits
                            + "\n顶部遮罩拦截 " + (tutorialFillSuppressed ? "已触发" : "未触发")
                            + "\n本次操作 " + (current == null || !status.equals("接口匹配") ? "等待兼容接口" : outcome));
                }
            },new IntentFilter("dev.hyperback.gestures.CORNER"),"dev.hyperback.gestures.permission.CONTROL_DEVELOPER_SWITCH",null,Context.RECEIVER_EXPORTED);
            return chain.proceed();
        });
        try {
            installShellHooks(module,loader);
            status = "接口匹配";
            try {
                Class<?> handle = Firmware.type("com.android.systemui.navigationbar.gestural.NavigationHandle",loader);
                module.hook(Firmware.method(handle,"onDraw",android.graphics.Canvas.class))
                        .setPriority(io.github.libxposed.api.XposedInterface.PRIORITY_HIGHEST).intercept(chain -> {
                    android.view.View view = (android.view.View)chain.getThisObject();
                    if (view.getDisplay() != null && view.getDisplay().getDisplayId() == 0
                            && !pills.containsKey(view)) {
                        pills.put(view,new float[]{view.getScaleX(),view.getScaleY(),view.getTranslationX()});
                        if (geometry != null && !ui.hasCallbacks(updatePills)) ui.post(updatePills);
                    }
                    return chain.proceed();
                });
            } catch (RuntimeException | LinkageError e) {
                Firmware.log("NavigationHandle hook unavailable " + e);
            }
        } catch (RuntimeException | LinkageError e) {
            status = "固件接口不兼容 " + e.getMessage();
        }
    }

    private void loadSide(Context context) {
        try {
            Bundle settings = context.getContentResolver().call(Config.URI,"features",null,null);
            if (settings != null) {
                boolean paused = settings.getBoolean("cornerPaused");
                boolean justPaused = paused && !cornerPaused;
                cornerPaused = paused;
                if (paused) requestedSide = 0;
                if (justPaused && geometry != null && controller != null) {
                    Firmware.call(controller,"stopOneHanded");
                }
                officialSide = settings.getInt("side");
                cornerScale = settings.getInt("cornerSize",Config.DEFAULT_CORNER_SIZE)/100f;
            }
        } catch (RuntimeException e) {
            Firmware.log("Corner side preference: "+e);
        }
    }

    private int pendingSide() {
        if (cornerPaused) return 0;
        return SystemClock.uptimeMillis() <= requestUntil && requestedSide != 0 ? requestedSide : officialSide;
    }

    private void installShellHooks(Module module, ClassLoader loader) {
        Class<?> wmshell = Firmware.type("com.android.systemui.wmshell.WMShell",loader);
        Class<?> oneHanded = Firmware.type(SHELL+"OneHanded",loader);
        Class<?> organizer = Firmware.type(SHELL+"OneHandedDisplayAreaOrganizer",loader);
        Class<?> helper = Firmware.type(SHELL+"OneHandedSurfaceTransactionHelper",loader);
        Class<?> touch = Firmware.type(SHELL+"OneHandedTouchHandler",loader);
        Class<?> tutorial = Firmware.type(SHELL+"OneHandedTutorialHandler",loader);
        Class<?> launcherControl = Firmware.type(SHELL+"OneHandedController$IOneHandedImpl",loader);
        Method launcherStop = Firmware.method(launcherControl,"stopOneHanded");
        Class<?> sysUiState = Firmware.type("com.android.systemui.model.SysUiStateImpl",loader);
        Method setFlag = Firmware.method(sysUiState,"setFlag",long.class,boolean.class);
        Method attach = Firmware.method(tutorial,"createViewAndAttachToWindow",Context.class);
        Method motion = Firmware.method(touch,"onMotionEvent",android.view.MotionEvent.class);
        Method fill = Firmware.method(tutorial,"fillBackgroundColor");
        Method stop = Firmware.method(Firmware.type(SHELL+"OneHandedController",loader),"stopOneHanded",int.class);
        Method init = Firmware.method(wmshell,"initOneHanded",oneHanded);
        Method schedule = Firmware.method(organizer,"scheduleOffset",int.class,int.class);
        Method translate = Firmware.method(helper,"translate",SurfaceControl.Transaction.class,SurfaceControl.class,float.class);
        Method reset = Firmware.method(organizer,"lambda$resetWindowsOffset$1",
                SurfaceControl.Transaction.class,Firmware.type("android.window.WindowContainerToken",loader),SurfaceControl.class);
        Method outside = Firmware.method(touch,"isWithinTouchOutsideRegion",float.class,float.class);
        Class<?>[] matrixArgs = {SurfaceControl.class,float.class,float.class,float.class,float.class};
        Firmware.method(SurfaceControl.Transaction.class,"setMatrix",matrixArgs);
        Method getLayout = Firmware.method(organizer,"getDisplayLayout");
        Firmware.method(getLayout.getReturnType(),"width");
        Firmware.method(getLayout.getReturnType(),"height");

        module.hook(launcherStop).intercept(chain -> {
            if (geometry == null) return chain.proceed();
            blockedLauncherExits++;
            return null;
        });
        module.hook(setFlag).intercept(chain -> {
            // The launcher should keep normal navigation while the corner transform is active.
            if (geometry != null && (long)chain.getArg(0) == 65536L && (boolean)chain.getArg(1)) {
                return chain.proceed(new Object[]{65536L,false});
            }
            return chain.proceed();
        });
        module.hook(stop).intercept(chain -> {
            int reason = (int)chain.getArg(0);
            // The stock controller uses 5 for task changes and 6 for its idle timer.
            if (geometry != null) {
                if (reason == 3) {
                    blockedImeExits++;
                    return null;
                }
                if (reason == 5 || reason == 6) return null;
                lastExitReason = reason;
            }
            return chain.proceed();
        });
        module.hook(attach).intercept(chain -> {
            int side = pendingSide();
            if (geometry == null && side <= 0) return chain.proceed();
            tutorialFillSuppressed = true;
            return null;
        });
        module.hook(motion).intercept(chain -> {
            var event = (android.view.MotionEvent)chain.getArg(0);
            Geometry active = geometry;
            if (active == null) return chain.proceed();
            int action = event.getActionMasked();
            if (action == android.view.MotionEvent.ACTION_DOWN) {
                downX = event.getX();
                downY = event.getY();
                startedAbove = downY >= 0 && downY < active.height*active.shrink();
            } else if (action == android.view.MotionEvent.ACTION_MOVE
                    || action == android.view.MotionEvent.ACTION_UP) {
                float slop = android.view.ViewConfiguration.getTouchSlop();
                if (Math.hypot(event.getX()-downX,event.getY()-downY) > slop) startedAbove = false;
            } else {
                startedAbove = false;
            }
            if (event.getPointerCount() != 1) startedAbove = false;
            try { return chain.proceed(); }
            finally {
                if (action == android.view.MotionEvent.ACTION_UP) startedAbove = false;
            }
        });
        module.hook(fill).intercept(chain -> {
            if (geometry == null) return chain.proceed();
            // The stock tutorial covers the original downward offset after entry ends.
            // That area extends across the top of the scaled corner content.
            tutorialFillSuppressed = true;
            return null;
        });
        module.hook(init).intercept(chain -> {
            controller = chain.getArg(0);
            return chain.proceed();
        });
        module.hook(schedule).intercept(chain -> {
            int offset = (int)chain.getArg(1);
            int side = pendingSide();
            if (offset > 0) requestedSide = 0;
            if (offset > 0 && side > 0) {
                try {
                    Object layout = getLayout.invoke(chain.getThisObject());
                    int width = (int)Firmware.call(layout,"width");
                    int height = (int)Firmware.call(layout,"height");
                    if (width > 0 && height > width) {
                        geometry = new Geometry(width,height,offset,side,cornerScale);
                        publishSide(side);
                    }
                } catch (ReflectiveOperationException | RuntimeException ignored) {}
            }
            return chain.proceed();
        });
        module.hook(translate).intercept(chain -> {
            Object result = chain.proceed();
            Geometry active = geometry;
            if (active == null) return result;
            var tx = (SurfaceControl.Transaction)chain.getArg(0);
            var surface = (SurfaceControl)chain.getArg(1);
            float progress = Math.max(0,Math.min(1,(float)chain.getArg(2)/active.offset));
            float inset = active.shrink()*progress;
            if (inset != pillInset) {
                pillInset = inset;
                if (!ui.hasCallbacks(updatePills)) ui.post(updatePills);
            }
            float scale = 1-inset;
            if (surface.isValid()) {
                Firmware.call(tx,"setMatrix",matrixArgs,surface,scale,0f,0f,scale);
                tx.setPosition(surface,active.side == 2 ? active.width*inset : 0,active.height*inset);
                transformed.put(surface,Boolean.TRUE);
            }
            return result;
        });
        module.hook(reset).intercept(chain -> {
            var tx = (SurfaceControl.Transaction)chain.getArg(0);
            var surface = (SurfaceControl)chain.getArg(2);
            if (transformed.remove(surface) != null && surface.isValid()) Firmware.call(tx,"setMatrix",matrixArgs,surface,1f,0f,0f,1f);
            if (geometry != null) publishSide(0);
            geometry = null;
            pillInset = 0;
            if (!ui.hasCallbacks(updatePills)) ui.post(updatePills);
            requestedSide = 0;
            return chain.proceed();
        });
        module.hook(outside).intercept(chain -> {
            Geometry active = geometry;
            if (active == null) return chain.proceed();
            float y = (float)chain.getArg(1);
            return startedAbove && y >= 0 && y < active.height*active.shrink();
        });
    }
}
