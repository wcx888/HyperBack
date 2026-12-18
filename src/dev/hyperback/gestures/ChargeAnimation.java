package dev.hyperback.gestures;
import android.animation.*;
import android.content.Context;
import android.graphics.Point;
import android.view.*;
import android.widget.FrameLayout;

final class ChargeAnimation {
    private static final String TAG = "AlphaCharge.wave";
    private static WaveChargeView wave(Object host) {
        ViewGroup content = (ViewGroup) Firmware.field(host, "mContentContainer");
        View found = content.findViewWithTag(TAG);
        return found instanceof WaveChargeView ? (WaveChargeView) found : null;
    }
    private interface Callback {
        void call(Object host, WaveChargeView wave, Object[] args) throws ReflectiveOperationException;
    }
    private static void setField(Object target, String name, Object value) throws IllegalAccessException {
        field(target.getClass(),name).set(target,value);
    }

    private static java.lang.reflect.Field field(Class<?> type,String name) {
        for (Class<?> current = type; current != null; current = current.getSuperclass()) {
            try {
                var field = current.getDeclaredField(name);
                field.setAccessible(true);
                return field;
            } catch (NoSuchFieldException ignored) {}
        }
        throw new IllegalArgumentException(name);
    }

    private static void after(Module module, Class<?> type, String name, Callback callback) {
        for (var method : type.getDeclaredMethods()) {
            if (!method.getName().equals(name)) continue;
            module.hook(method).intercept(chain -> {
                Object result = chain.proceed();
                try {
                    WaveChargeView view = wave(chain.getThisObject());
                    if (view != null) callback.call(chain.getThisObject(),view,chain.getArgs().toArray());
                } catch (RuntimeException | ReflectiveOperationException e) {
                    Firmware.log("AlphaCharge "+name+": "+e);
                }
                return result;
            });
        }
    }

    private static void restore(FrameLayout host,View original) throws ReflectiveOperationException {
        View replacement = (View)Firmware.field(host,"mChargeView");
        if (replacement == original || !(replacement instanceof ViewGroup group)
                || group.findViewWithTag(TAG)==null) return;
        int position = host.indexOfChild(replacement);
        if (position < 0 || original.getParent()!=null) return;
        host.addView(original,position,replacement.getLayoutParams());
        try {
            setField(host,"mChargeView",original);
        } catch (ReflectiveOperationException | RuntimeException error) {
            host.removeView(original);
            throw error;
        }
        host.removeView(replacement);
    }

    static void install(Module module, ClassLoader loader) {
        if (android.os.Build.VERSION.SDK_INT < 33) return;
        try {
            Class<?> container;
            try {
                container = Firmware.type("com.miui.charge.container.MiuiChargeContainerView",loader);
            } catch (IllegalStateException e) {
                container = Firmware.type("com.android.keyguard.charge.container.MiuiChargeContainerView",loader);
            }
            Class<?> carrier = Firmware.type(container.getPackage().getName()+".IChargeView",loader);
            for (String field : new String[]{"mContentContainer", "mEnterAnimatorSet",
                    "mDismissAnimatorSet", "mQuartOutInterpolator", "mScreenSize"}) {
                field(carrier, field);
            }
            field(container, "mChargeView");
            java.lang.reflect.Constructor<?> constructor = carrier.getDeclaredConstructor(
                Context.class, android.util.AttributeSet.class, int.class);
            constructor.setAccessible(true);
            var originals = new java.util.WeakHashMap<FrameLayout,View>();
            module.hook(Firmware.method(android.app.Instrumentation.class,"callApplicationOnCreate",
                    android.app.Application.class)).intercept(chain -> {
                Object result = chain.proceed();
                Context context = (Context)chain.getArg(0);
                context.getContentResolver().registerContentObserver(Config.topic("front_power"),false,
                        new android.database.ContentObserver(new android.os.Handler(android.os.Looper.getMainLooper())) {
                            @Override public void onChange(boolean selfChange) {
                                try {
                                    android.os.Bundle options = context.getContentResolver().call(Config.URI,"features",null,null);
                                    if (options == null || options.getBoolean("charge")) return;
                                    for (var entry : new java.util.ArrayList<>(originals.entrySet())) {
                                        FrameLayout parent = entry.getKey();
                                        if (parent == null) continue;
                                        try {
                                            restore(parent,entry.getValue());
                                            originals.remove(parent);
                                        } catch (RuntimeException | ReflectiveOperationException error) {
                                            Firmware.log("AlphaCharge restore: "+error);
                                        }
                                    }
                                } catch (RuntimeException error) {
                                    Firmware.log("AlphaCharge settings: "+error);
                                }
                            }
                        });
                return result;
            });
            after(module,carrier, "initAnimator", (host, view, args) ->
                setField(host, "mEnterAnimatorSet", view.initAnimator()));
            after(module,carrier, "setProgress", (host, view, args) -> view.setProgress((Integer) args[0]));
            after(module,carrier, "startAnimationOnChildView", (host, view, args) -> {
                ScreenCharge.lastNativeAnimation = android.os.SystemClock.uptimeMillis();
                view.startAnimationOnChildView();
            });
            after(module,carrier, "stopChildAnimation", (host, view, args) -> view.stopChildAnimation());
            after(module,carrier, "setComponentTransparent", (host, view, args) ->
                view.setComponentTransparent((Boolean) args[0]));
            after(module,carrier, "startDismiss", (host, view, args) -> {
                AnimatorSet animator = (AnimatorSet) Firmware.field(host, "mDismissAnimatorSet");
                if (animator != null && !animator.isStarted()) view.startDismiss((String) args[0], animator);
            });
            for (var hostConstructor : container.getDeclaredConstructors()) {
                module.hook(hostConstructor).intercept(chain -> {
                    Object result = chain.proceed();
                    FrameLayout parent = (FrameLayout) chain.getThisObject();
                    if (parent.findViewWithTag(TAG) != null) return result;
                    int style;
                    try {
                        android.os.Bundle options = parent.getContext().getContentResolver().call(Config.URI,"features",null,null);
                        if (options == null || !options.getBoolean("charge")) return result;
                        style = options.getInt("chargeStyle");
                    } catch (RuntimeException e) { return result; }
                    View original = (View) Firmware.field(parent, "mChargeView");
                    int index = parent.indexOfChild(original);
                    FrameLayout replacement = null;
                    try {
                        if (index < 0) return result;
                        replacement = (FrameLayout) constructor.newInstance(parent.getContext(), null, 0);
                        WaveChargeView renderer = new WaveChargeView(parent.getContext(), replacement,
                            (TimeInterpolator) Firmware.field(replacement, "mQuartOutInterpolator"),
                            (Point) Firmware.field(replacement, "mScreenSize"),
                            error -> Firmware.log("AlphaCharge gradient fallback: " + error),style == 2);
                        renderer.setTag(TAG);
                        ViewGroup content = (ViewGroup) Firmware.field(replacement, "mContentContainer");
                        content.addView(renderer, new FrameLayout.LayoutParams(-1, -1));
                        parent.addView(replacement, index, original.getLayoutParams());
                        setField(parent, "mChargeView", replacement);
                        parent.removeView(original);
                        originals.put(parent,original);
                        Firmware.log("AlphaCharge renderer attached");
                    } catch (Throwable error) {
                        if (replacement != null) parent.removeView(replacement);
                        setField(parent, "mChargeView", original);
                        if (original.getParent() == null && index >= 0) parent.addView(original, index);
                        Firmware.log("AlphaCharge original restored: " + error);
                    }
                    return result;
                });
            }
            try {
                Class<?> animation = Firmware.type(container.getPackage().getName()+".MiuiChargeAnimationView",loader);
                module.hook(Firmware.method(animation,"onChargeAnimationStart")).intercept(chain -> {
                    View root = (View)chain.getThisObject();
                    try {
                        Object host = Firmware.field(root,"mChargeContainerView");
                        if (host != null) {
                            WaveChargeView renderer = wave(Firmware.field(host,"mChargeView"));
                            if (renderer != null) renderer.coverBehind(root);
                        }
                    } catch (RuntimeException error) {
                        Firmware.log("AlphaCharge opaque backdrop: "+error);
                    }
                    return chain.proceed();
                });
            } catch (RuntimeException | LinkageError error) {
                Firmware.log("AlphaCharge animation root unavailable: "+error);
            }
            Firmware.log("AlphaCharge hooks registered");
        } catch (Throwable error) {
            Firmware.log("AlphaCharge unsupported SystemUI: " + error);
        }
    }
}
