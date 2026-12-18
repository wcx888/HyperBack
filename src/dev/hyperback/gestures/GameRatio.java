package dev.hyperback.gestures;

import android.os.Build;
import android.util.Log;
import io.github.libxposed.api.XposedModule;
import org.json.JSONArray;
import org.json.JSONException;
import org.json.JSONObject;

final class GameRatio {
    static final String PREFERENCES = "game_ratio_boot", STATE = "state";
    static final String SAFE = "safe_mode";
    static final String RECORD = "record_logs";
    private static final String TAG = "HyperBackGameRatio";
    static final String ENABLED = "game_ratio_boot_enabled", PRESET = "game_ratio_preset";
    static final String WIDTH = "game_ratio_width", HEIGHT = "game_ratio_height";
    static final float[] VALUES = {0, 16f / 9, 21f / 9, 26f / 9};
    private static final String PROPERTY = "ro.config.miui_compat_enable";

    static boolean supportedDevice() {
        return "popsicle".equals(Build.DEVICE) || "piano".equals(Build.DEVICE);
    }

    static float validated(String width, String height) {
        try {
            float x = Float.parseFloat(width.trim()), y = Float.parseFloat(height.trim());
            float ratio = x / y;
            return x > 0 && y > 0 && Float.isFinite(x) && Float.isFinite(y) && ratio >= 1 && ratio <= 4 ? ratio : 0;
        } catch (NumberFormatException invalid) { return 0; }
    }

    // Negative means disabled, zero enables the toolkit with its native preset.
    private record Startup(float ratio, boolean record) {}

    private static Startup startup(XposedModule module, String scope) {
        try {
            var settings = module.getRemotePreferences(PREFERENCES);
            float ratio = settings.getBoolean(SAFE,false) ? -1f : settings.getFloat(STATE, -1f);
            boolean record = settings.getBoolean(RECORD,false);
            if (record) module.log(Log.INFO, TAG, scope+" startup, ratio="+ratio);
            return new Startup(ratio,record);
        } catch (RuntimeException error) {
            module.log(Log.WARN, TAG, scope+" configuration unavailable at startup", error);
            return new Startup(-1f,false);
        }
    }

    static void installToolbox(XposedModule module, ClassLoader loader) {
        if (!supportedDevice()) return;
        Startup startup = startup(module,"securitycenter");
        float ratio = startup.ratio();
        if (!(ratio >= 0 && ratio <= 4)) return;
        try {
            Class<?> manager = Class.forName("android.sizecompat.MiuiSizeCompatManager", false, loader);
            if (ratio >= 1 || startup.record()) {
                module.hook(manager.getDeclaredMethod("setMiuiGameSizeCompatList", String.class, boolean.class))
                        .intercept(chain -> {
                            String original = (String) chain.getArg(0);
                            String updated = ratio >= 1 ? rewrite(original, ratio) : original;
                            if (!startup.record()) return updated == original ? chain.proceed()
                                    : chain.proceed(new Object[]{updated, chain.getArg(1)});
                            long start = android.os.SystemClock.uptimeMillis();
                            Log.i(TAG,"toolbox request: ratio="+ratio+", changed="+(updated != original)
                                    +", override="+chain.getArg(1));
                            try {
                                return updated == original ? chain.proceed()
                                        : chain.proceed(new Object[]{updated,chain.getArg(1)});
                            } finally {
                                Log.i(TAG,"toolbox request exited, elapsed="+(android.os.SystemClock.uptimeMillis()-start)+"ms");
                            }
                        });
            }
            if (startup.record()) module.log(Log.INFO, TAG, "securitycenter hooks ready");
            if ("piano".equals(Build.DEVICE)) {
                Class<?> gate = Class.forName("t9.l", false, loader);
                module.hook(gate.getDeclaredMethod("o")).intercept(chain -> true);
                module.hook(gate.getDeclaredMethod("k", String.class)).intercept(chain -> true);
            } else {
                Class<?> properties = Class.forName("android.os.SystemProperties");
                module.hook(properties.getDeclaredMethod("getBoolean", String.class, boolean.class))
                        .intercept(chain -> PROPERTY.equals(chain.getArg(0)) || (boolean) chain.proceed());
            }
        } catch (ReflectiveOperationException | RuntimeException | LinkageError error) {
            module.log(Log.WARN, "HyperBack", "Game ratio toolbox unavailable", error);
        }
    }

    static void installSystem(XposedModule module, ClassLoader loader) {
        if (!supportedDevice()) return;
        Startup startup = startup(module,"system_server");
        float ratio = startup.ratio();
        if (!(ratio >= 0 && ratio <= 4)) return;
        try {
            Class<?> mode = Class.forName("android.sizecompat.MiuiAppSizeCompatModeImpl", false, loader);
            module.hook(mode.getDeclaredMethod("isEnabled")).intercept(chain -> true);
            if (startup.record()) module.log(Log.INFO, TAG, "system_server hook ready");
        } catch (ReflectiveOperationException | RuntimeException | LinkageError error) {
            module.log(Log.WARN, "HyperBack", "Game ratio framework unavailable", error);
        }
    }

    private static String rewrite(String original, float ratio) {
        if (original == null || original.isEmpty()) return original;
        try {
            JSONArray list = new JSONArray(original);
            String value = Float.toString(ratio);
            boolean changed = false;
            for (int i = 0; i < list.length(); i++) {
                JSONObject entry = list.getJSONObject(i);
                if (entry.optDouble("aspectRatio", 0) > 0 && !value.equals(entry.optString("aspectRatio"))) {
                    entry.put("aspectRatio", value);
                    changed = true;
                }
            }
            return changed ? list.toString() : original;
        } catch (JSONException invalid) { return original; }
    }
}
