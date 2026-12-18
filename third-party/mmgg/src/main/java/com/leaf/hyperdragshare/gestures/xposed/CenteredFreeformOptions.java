package com.leaf.hyperdragshare.gestures.xposed;

import android.app.ActivityOptions;
import android.content.Context;
import android.graphics.Rect;
import android.net.Uri;
import android.view.WindowManager;

import com.leaf.hyperdragshare.compat.xposed.XposedHelpers;

public final class CenteredFreeformOptions {
    public static final String ENABLED = "center_native_freeform";
    private static final Uri CONFIG = Uri.parse("content://dev.hyperback.gestures.config/gestures");

    private CenteredFreeformOptions() {}

    static boolean enabled(Context context) {
        try {
            var config = context.getContentResolver().call(CONFIG, ENABLED, null, null);
            return config != null && config.getBoolean(ENABLED);
        } catch (RuntimeException error) {
            return false;
        }
    }

    public static ActivityOptions place(Context context, String packageName, ActivityOptions original,
                                        ClassLoader loader) {
        Rect launch = original == null ? null : original.getLaunchBounds();
        if (launch == null || launch.isEmpty()) return original;
        try {
            Class<?> utils = XposedHelpers.findClass("android.util.MiuiMultiWindowUtils", loader);
            Rect display = context.getSystemService(WindowManager.class).getCurrentWindowMetrics().getBounds();
            Object result = XposedHelpers.callStaticMethod(utils, "getFreeformRect", context,
                    false, display.height() >= display.width(), false, launch.width() > launch.height(),
                    new Rect(), packageName, false, false, 0, 0, true);
            if (result instanceof Rect centered && !centered.isEmpty()) {
                // Explicit coordinates let the system position the window without overlap avoidance.
                Object options = XposedHelpers.callStaticMethod(utils, "makeActivityOptions",
                        context, packageName, centered.left, centered.top);
                if (options instanceof ActivityOptions nativeOptions) return nativeOptions;
            }
        } catch (RuntimeException | LinkageError unavailable) {
            // The ordinary native options also support older firmware.
        }
        return original;
    }
}
