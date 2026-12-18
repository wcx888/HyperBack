package dev.hyperback.gestures;

import android.app.Application;
import android.content.*;
import android.os.*;

/** Only a held gesture owns a service connection. Release before cold start discards it. */
final class VoiceBridge {
    static final String PKG = "com.miui.voiceassist";
    static final String ACTION = "dev.hyperback.gestures.PTT";
    static final ComponentName SERVICE = new ComponentName(PKG,"com.xiaomi.voiceassistant.VoiceService");
    private ServiceConnection connection;
    private long session;
    private boolean started;

    void begin(Context context, Handler worker, long id) {
        end(context,false);
        session = id;
        ServiceConnection candidate = new ServiceConnection() {
            private void ready() {
                if (connection != this || started) return;
                started = true;
                signal(context,"start");
            }
            public void onServiceConnected(ComponentName name, IBinder binder) { ready(); }
            public void onNullBinding(ComponentName name) { ready(); }
            public void onServiceDisconnected(ComponentName name) { if (connection == this) end(context,false); }
            public void onBindingDied(ComponentName name) { if (connection == this) end(context,false); }
        };
        connection = candidate;
        try {
            if (!context.bindService(new Intent().setComponent(SERVICE),Context.BIND_AUTO_CREATE,worker::post,candidate)) connection = null;
        } catch (RuntimeException e) { connection = null; android.util.Log.w("HyperBack","Voice bind failed",e); }
    }
    void end(Context context, boolean commit) {
        ServiceConnection old = connection;
        connection = null;
        if (old == null) return;
        try { if (started) signal(context,commit ? "finish" : "cancel"); }
        catch (RuntimeException e) { android.util.Log.w("HyperBack","Voice release failed",e); }
        finally {
            started = false;
            try { context.unbindService(old); } catch (RuntimeException ignored) { }
        }
    }
    private void signal(Context c, String phase) {
        c.sendBroadcast(new Intent(ACTION).setPackage(PKG).addFlags(Intent.FLAG_RECEIVER_FOREGROUND)
                .putExtra("phase",phase).putExtra("id",session).putExtra("time",SystemClock.uptimeMillis()));
    }
    static boolean fromPill(String source) {
        return "double_click_fullscreen_gesture_line".equals(source) || "double_click_full_screen_gesture_line".equals(source)
                || "long_press_fullscreen_gesture_line".equals(source) || "long_press_full_screen_gesture_line".equals(source)
                || "double_click_and_long_click_fullscreen_gesture_line".equals(source)
                || "double_click_and_long_click_full_screen_gesture_line".equals(source)
                || "double_click_and_long_press_full_screen_gesture_line".equals(source);
    }
    static void install(Module module,ClassLoader loader) {
        try {
            Class<?> service = Firmware.type("com.xiaomi.voiceassistant.VoiceService",loader);
            module.hook(Firmware.method(service,"processIntent",Intent.class)).intercept(chain -> {
                Intent intent = (Intent)chain.getArg(0);
                if (intent != null && !intent.getBooleanExtra("dev.hyperback.gestures.EXPLICIT_ASSIST",false)
                        && fromPill(intent.getStringExtra("voice_assist_start_from_key"))) {
                    Context c = (Context)chain.getThisObject();
                    try {
                        android.view.Display display = c.getSystemService(android.hardware.display.DisplayManager.class).getDisplay(0);
                        if (display != null && display.getRotation() == 0 && display.getState() == android.view.Display.STATE_ON &&
                                !c.getSystemService(android.app.KeyguardManager.class).isKeyguardLocked() &&
                                android.provider.Settings.Global.getInt(c.getContentResolver(),"force_fsg_nav_bar",
                                    android.provider.Settings.Secure.getInt(c.getContentResolver(),"navigation_mode",0)==2 ? 1 : 0)==1) {
                            Bundle state = c.getContentResolver().call(Config.URI,"visual",null,null);
                            if (state != null && state.getBoolean("takeover")) {
                                String source = intent.getStringExtra("voice_assist_start_from_key");
                                boolean nativeDouble = source.contains("double_click") && state.getBoolean("nativeDouble");
                                boolean nativeHold = (source.contains("long_press") || source.contains("long_click"))
                                        && state.getBoolean("nativeHold");
                                if (!nativeDouble && !nativeHold) return null;
                            }
                        }
                    } catch (RuntimeException error) { Firmware.log("HyperBack assistant config: "+error); }
                }
                return chain.proceed();
            });
        } catch (RuntimeException | LinkageError e) { Firmware.log("HyperBack assistant source filter unavailable: "+e); }
        module.hook(Firmware.method(android.app.Instrumentation.class,"callApplicationOnCreate",Application.class)).intercept(chain -> {
                Object result = chain.proceed();
                Application app = (Application)chain.getArg(0);
                app.registerReceiver(new BroadcastReceiver() {
                    private Object manager;
                    private long active;
                    private final Handler main = new Handler(Looper.getMainLooper());
                    private final Runnable expiry = () -> release(false);
                    private void release(boolean commit) {
                        main.removeCallbacks(expiry);
                        Object current = manager;
                        manager = null;
                        if (current == null) return;
                        try { Firmware.call(current,"onRelease",new Class<?>[]{Boolean.class},commit); }
                        catch (Throwable error) { Firmware.log("HyperBack PTT release: "+error); }
                    }
                    public void onReceive(Context c, Intent intent) {
                        long id = intent.getLongExtra("id",-1);
                        String phase = intent.getStringExtra("phase");
                        try {
                            if ("start".equals(phase)) {
                                if (SystemClock.uptimeMillis()-intent.getLongExtra("time",0)>1000) return;
                                release(false);
                                Object ui = Firmware.call(Firmware.type("com.xiaomi.voiceassistant.UiManager",loader),"getInstance",new Class<?>[]{Context.class},app);
                                Object bar = Firmware.call(ui,"getFloatManager");
                                Object candidate = Firmware.call(bar,"getGestureLineManualRecordManager");
                                Firmware.method(candidate.getClass(),"onRelease",Boolean.class);
                                manager = candidate;
                                active = id;
                                Firmware.call(manager,"startGestureLineManualRecord",new Class<?>[]{Runnable.class},new Object[]{null});
                                main.postDelayed(expiry,30000);
                            } else if (active == id) release("finish".equals(phase));
                        } catch (Throwable error) { release(false); Firmware.log("HyperBack PTT: "+error); }
                    }
                },new IntentFilter(ACTION),"android.permission.STATUS_BAR_SERVICE",null,Context.RECEIVER_EXPORTED);
                return result;
        });
    }
}
