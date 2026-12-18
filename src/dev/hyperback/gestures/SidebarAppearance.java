package dev.hyperback.gestures;

import android.animation.ValueAnimator;
import android.content.Context;
import android.database.ContentObserver;
import android.os.Handler;
import android.os.HandlerThread;
import android.os.Looper;
import android.util.AttributeSet;
import android.view.MotionEvent;
import android.view.View;
import java.lang.ref.WeakReference;

final class SidebarAppearance {
    private static final String HANDLE = "com.miui.dock.sidebar.RegionSamplingImageView";
    private static final long REVEAL_MS = 2000;
    private final Handler main = new Handler(Looper.getMainLooper());
    private Handler background;
    private Context context;
    private WeakReference<View> handle = new WeakReference<>(null);
    private int mode;
    private float stockAlpha = 1f;
    private boolean ownsAlpha;
    private ValueAnimator animation;
    private final Runnable hide = () -> fade(0f);

    static void install(Module module, ClassLoader loader) {
        try {
            Class<?> type = Firmware.type(HANDLE,loader);
            var constructor = type.getDeclaredConstructor(Context.class,AttributeSet.class);
            var dispatch = Firmware.method(type,"dispatchTouchEvent",MotionEvent.class);
            var appearance = new SidebarAppearance();
            module.hook(constructor).intercept(chain -> {
                Object result = chain.proceed();
                View view = (View) chain.getThisObject();
                view.addOnAttachStateChangeListener(new View.OnAttachStateChangeListener() {
                    @Override public void onViewAttachedToWindow(View attached) { appearance.attach(attached); }
                    @Override public void onViewDetachedFromWindow(View detached) { appearance.detach(detached); }
                });
                return result;
            });
            module.hook(dispatch).intercept(chain -> {
                View view = (View) chain.getThisObject();
                if (appearance.handle.get() == view) appearance.onTouch((MotionEvent) chain.getArg(0));
                return chain.proceed();
            });
        } catch (ReflectiveOperationException | RuntimeException | LinkageError error) {
            Firmware.log("Sidebar appearance unavailable: "+error);
        }
    }

    private void attach(View view) {
        if (view.getDisplay() == null || view.getDisplay().getDisplayId() != 0) return;
        View previous = handle.get();
        if (previous != null && previous != view) detach(previous);
        handle = new WeakReference<>(view);
        if (background == null) {
            context = view.getContext().getApplicationContext();
            HandlerThread thread = new HandlerThread("HyperBackSidebar");
            thread.start();
            background = new Handler(thread.getLooper());
            context.getContentResolver().registerContentObserver(Config.URI,false,new ContentObserver(background) {
                @Override public void onChange(boolean selfChange) { loadMode(); }
            });
        }
        applyVisibility();
        background.post(this::loadMode);
    }

    private void detach(View view) {
        if (handle.get() != view) return;
        main.removeCallbacks(hide);
        cancelAnimation();
        if (ownsAlpha) view.setTransitionAlpha(stockAlpha);
        ownsAlpha = false;
        handle.clear();
    }

    private void loadMode() {
        try {
            var state = context.getContentResolver().call(Config.URI,"features",null,null);
            if (state == null) return;
            int selected = state.getInt(Config.SIDEBAR_MODE,Config.SIDEBAR_SYSTEM);
            main.post(() -> {
                if (mode == selected) return;
                mode = selected;
                applyVisibility();
            });
        } catch (RuntimeException ignored) {
            // Keep the current mode if the settings process is temporarily unavailable.
        }
    }

    private void onTouch(MotionEvent event) {
        if (mode != Config.SIDEBAR_AUTO || event.getActionMasked() != MotionEvent.ACTION_DOWN) return;
        View view = handle.get();
        if (view == null || !ownsAlpha) return;
        main.removeCallbacks(hide);
        fade(stockAlpha);
        main.postDelayed(hide,REVEAL_MS);
    }

    private void applyVisibility() {
        main.removeCallbacks(hide);
        cancelAnimation();
        View view = handle.get();
        if (view == null) return;
        if (mode == Config.SIDEBAR_SYSTEM) {
            if (ownsAlpha) view.setTransitionAlpha(stockAlpha);
            ownsAlpha = false;
            return;
        }
        if (!ownsAlpha) {
            stockAlpha = view.getTransitionAlpha();
            ownsAlpha = true;
        }
        // Change painting only. The stock view and its gesture listener stay in place.
        view.setTransitionAlpha(0f);
    }

    private void fade(float target) {
        View view = handle.get();
        if (view == null || !ownsAlpha) return;
        cancelAnimation();
        if (target == view.getTransitionAlpha()) return;
        animation = ValueAnimator.ofFloat(view.getTransitionAlpha(),target);
        animation.setDuration(target == 0f ? 180 : 90);
        animation.addUpdateListener(value -> view.setTransitionAlpha((float) value.getAnimatedValue()));
        animation.start();
    }

    private void cancelAnimation() {
        if (animation != null) animation.cancel();
        animation = null;
    }
}
