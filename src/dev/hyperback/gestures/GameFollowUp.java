package dev.hyperback.gestures;

import android.content.Context;
import android.os.Build;
import android.os.Bundle;
import io.github.libxposed.api.XposedInterface.Invoker;
import java.lang.reflect.Method;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import org.json.JSONObject;

final class GameFollowUp {
    static final String PACKAGE = "com.miui.securitycenter";
    static final String ENABLED = "game_follow_up";
    private static final int FOLLOW_UP = 10001;
    private static final int GAME_PACKAGE = 10100;
    private static final int FIRST_POLICY_COMMAND = 101;
    private static final Pattern LEVEL_RANGE = Pattern.compile(
            "\"LEVEL\"\\s*:\\s*\\d+\\s*//\\s*range\\s*\\[\\s*1\\s*,\\s*2\\s*,\\s*3\\s*\\]");
    private static final Path LEGACY_PROFILE = Path.of("/odm/etc/touch/gameturbotool.json");

    private static final class GameSession {
        final String game;
        volatile int confirmedMaximum;

        GameSession(String game) {
            this.game = game;
        }
    }

    private volatile GameSession session = new GameSession("");
    private int legacyMaximum = -1;

    static void install(Module module, ClassLoader loader) {
        if (!"popsicle".equals(Build.DEVICE)) return;
        try {
            Class<?> touchFeature = Firmware.type("miui.util.ITouchFeature", loader);
            Class<?> activityThread = Firmware.type("android.app.ActivityThread", null);
            GameFollowUp controller = new GameFollowUp();
            Method setMode = Firmware.method(touchFeature, "setTouchMode", int.class, int.class, int.class);
            controller.observeGameChanges(module, touchFeature);
            module.hook(setMode)
                    .intercept(chain -> {
                        int panel = (int) chain.getArg(0);
                        int mode = (int) chain.getArg(1);
                        int requested = (int) chain.getArg(2);
                        if (panel != 0 || mode != FOLLOW_UP || requested < 0 || requested >= FIRST_POLICY_COMMAND)
                            return chain.proceed();
                        if (requested == 0 || !enabled(activityThread)) {
                            controller.clearLevel(requested == 0 ? "official off" : "module off");
                            return chain.proceed();
                        }
                        GameSession active = controller.session;
                        Object feature = chain.getThisObject();
                        int maximum = maximum(feature);
                        boolean legacy = maximum <= 0 && controller.legacyMaximum() == 3;
                        if (legacy) maximum = 3;
                        if (maximum == 0) active.confirmedMaximum = 0;
                        int confirmed = active.confirmedMaximum;
                        boolean cached = maximum < 0 && confirmed > 0 && !active.game.isEmpty();
                        int level = Math.max(requested, cached ? confirmed : maximum);
                        Object result = level == requested ? chain.proceed()
                                : chain.proceed(new Object[]{panel, mode, level});
                        if (Boolean.TRUE.equals(result) && maximum > 0 && level == maximum) {
                            active.confirmedMaximum = maximum;
                        }
                        if (level != requested && Boolean.FALSE.equals(result)) {
                            active.confirmedMaximum = 0;
                            Firmware.log("Game follow-up: "+requested+" -> "+level+" rejected, using official level");
                            return module.getInvoker(setMode).setType(Invoker.Type.ORIGIN)
                                    .invoke(feature, panel, mode, requested);
                        }
                        Firmware.log("Game follow-up: "+requested+" -> "+level+", max="+maximum
                                +", legacy="+legacy+", cached="+cached+", accepted="+Boolean.TRUE.equals(result));
                        return result;
                    });
        } catch (RuntimeException | LinkageError error) {
            Firmware.log("Game follow-up hook unavailable: "+error);
        }
    }

    private void observeGameChanges(Module module, Class<?> touchFeature) {
        Method packageMethod = Firmware.optional(touchFeature, "setModePackageName", int.class, int.class, String.class);
        if (packageMethod != null) {
            module.hook(packageMethod).intercept(chain -> {
                Object result = chain.proceed();
                if ((int) chain.getArg(0) == 0 && (int) chain.getArg(1) == GAME_PACKAGE
                        && chain.getArg(2) instanceof String game && !game.equals(session.game)) {
                    session = new GameSession(game);
                    Firmware.log("Game follow-up: official game changed");
                }
                return result;
            });
        }
        Method resetMethod = Firmware.optional(touchFeature, "resetTouchMode", int.class, int.class);
        if (resetMethod != null) {
            module.hook(resetMethod).intercept(chain -> {
                if ((int) chain.getArg(0) == 0 && (int) chain.getArg(1) == FOLLOW_UP) clearLevel("official reset");
                return chain.proceed();
            });
        }
    }

    private void clearLevel(String reason) {
        GameSession active = session;
        session = new GameSession(active.game);
        if (active.confirmedMaximum > 0) {
            Firmware.log("Game follow-up: "+reason);
        }
    }

    private static boolean enabled(Class<?> activityThread) {
        try {
            Context context = (Context) Firmware.call(activityThread, "currentApplication");
            if (context == null) return false;
            Bundle config = context.getContentResolver().call(Config.URI, ENABLED, null, null);
            return config != null && config.getBoolean("enabled");
        } catch (RuntimeException | LinkageError error) {
            return false;
        }
    }

    private static int maximum(Object feature) {
        try {
            Object result = Firmware.call(feature, "getModeValues",
                    new Class<?>[]{int.class, int.class}, 0, FOLLOW_UP);
            // The toolbox encodes support in the low byte and the maximum in bits 16–23.
            if (!(result instanceof int[] values) || values.length == 0 || values[0] == -1) return -1;
            if ((values[0] & 0xff) == 0) return 0;
            int maximum = (values[0] >>> 16) & 0xff;
            return maximum < FIRST_POLICY_COMMAND ? maximum : 0;
        } catch (RuntimeException | LinkageError error) {
            return -1;
        }
    }

    private synchronized int legacyMaximum() {
        if (legacyMaximum >= 0) return legacyMaximum;
        legacyMaximum = 0;
        try {
            String raw = Files.readString(LEGACY_PROFILE);
            Matcher section = Pattern.compile("\"SUPER CORE\"\\s*:\\s*\\{([^}]*)\\}", Pattern.DOTALL).matcher(raw);
            if (!section.find() || !LEVEL_RANGE.matcher(section.group(1)).find()) return 0;
            JSONObject profile = new JSONObject(raw.replaceAll("(?m)\\s*//[^\\r\\n]*$", ""));
            JSONObject core = profile.getJSONObject("SUPER CORE");
            if ("popsicle".equals(profile.optString("product")) && core.optInt("MODE") == FOLLOW_UP
                    && core.optInt("LEVEL") >= 1 && core.optInt("LEVEL") <= 3) legacyMaximum = 3;
        } catch (Exception error) {
            Firmware.log("Game follow-up: legacy profile unavailable");
        }
        return legacyMaximum;
    }
}
