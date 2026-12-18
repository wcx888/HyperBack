package dev.hyperback.gestures;

import android.app.Application;
import android.content.SharedPreferences;
import io.github.libxposed.service.XposedService;
import com.leaf.hyperdragshare.codex.HookFeatureService;

public final class HyperBackApp extends Application {
    @Override public void onCreate() {
        super.onCreate();
        // libxposed 102 keeps only one listener. Share its state with the gesture UI.
        connection();
    }

    private static XposedService connection() {
        return HookFeatureService.INSTANCE.getService().getValue();
    }

    static boolean connected(){return connection()!=null;}

    static final String MMGG_ENGINE = "mmgg_engine";

    boolean gesturesEnabled() {
        XposedService bound=connection();
        return bound!=null && bound.getRemotePreferences("mmgg_hook_features").getBoolean("gestures",
                bound.getRemotePreferences(MMGG_ENGINE).getBoolean("enabled",false));
    }

    SharedPreferences mmggPreferences() {
        XposedService bound = connection();
        return bound == null ? null : bound.getRemotePreferences(MMGG_ENGINE);
    }

    SharedPreferences ratioPreferences() {
        XposedService bound = connection();
        return bound == null ? null : bound.getRemotePreferences(GameRatio.PREFERENCES);
    }
}
