package com.backpad.pad;

import android.content.Context;
import android.content.SharedPreferences;
import android.util.AtomicFile;

import java.io.File;
import java.io.FileOutputStream;
import java.io.IOException;
import java.nio.charset.StandardCharsets;

/** 共享配置读写 */
public final class Prefs {
    public static final String NAME = "backpad";

    public static boolean landscape(Context c) {
        return c.getSharedPreferences(NAME, 0).getBoolean("editLandscape", true);
    }
    public static String profileId(Context c) {
        Profiles.P p = Profiles.active(c);
        return p == null ? "default" : p.id;
    }
    static String prefix(Context c) {
        return "profile_" + profileId(c) + (landscape(c) ? "_land_" : "_port_");
    }
    static String targetRatioKey(Context context) {
        return prefix(context) + "target_ratio";
    }

    public static void saveDstPx(Context c, float l, float t, float r, float b) {
        c.getSharedPreferences(NAME, 0).edit()
                .putFloat(prefix(c) + "dpx_l", l).putFloat(prefix(c) + "dpx_t", t)
                .putFloat(prefix(c) + "dpx_r", r).putFloat(prefix(c) + "dpx_b", b)
                .putBoolean(prefix(c) + "hasDstPx", true)
                .apply();
    }

    public static float[] loadDstPx(Context c) {
        android.content.SharedPreferences sp = c.getSharedPreferences(NAME, 0);
        if (!sp.getBoolean(prefix(c) + "hasDstPx", false)) {
            Profiles.P profile = Profiles.active(c);
            if (landscape(c) && profile != null)
                return valid(c, profile.rect());
            if (profile == null && landscape(c) && sp.getBoolean("hasDstPx", false)) {
                return valid(c, new float[]{sp.getFloat("dpx_l", 0), sp.getFloat("dpx_t", 0),
                    sp.getFloat("dpx_r", 0), sp.getFloat("dpx_b", 0)});
            }
            return null;
        }
        return valid(c, new float[]{
                sp.getFloat(prefix(c) + "dpx_l", 0), sp.getFloat(prefix(c) + "dpx_t", 0),
                sp.getFloat(prefix(c) + "dpx_r", 0), sp.getFloat(prefix(c) + "dpx_b", 0)});
    }

    /** Normalized edges in the rear touch driver's coordinate space. */
    static final class RearInput {
        final float[] edges;
        final boolean cameraRight;

        RearInput(float[] edges, boolean cameraRight) {
            this.edges = edges;
            this.cameraRight = cameraRight;
        }
    }

    static File rearInputFile(Context context) {
        return new File(context.getFilesDir(), "rear-input-region");
    }

    static RearInput loadRearInput(Context context) {
        try {
            String[] fields = new String(new AtomicFile(rearInputFile(context)).readFully(),
                    StandardCharsets.US_ASCII).trim().split(",");
            if (fields.length == 5 && ("0".equals(fields[4]) || "1".equals(fields[4]))) {
                float[] edges = {Float.parseFloat(fields[0]), Float.parseFloat(fields[1]),
                        Float.parseFloat(fields[2]), Float.parseFloat(fields[3])};
                if (validRearInput(edges)) return new RearInput(edges, "1".equals(fields[4]));
            }
        } catch (IOException | NumberFormatException ignored) { }

        SharedPreferences prefs = context.getSharedPreferences(NAME, 0);
        float[] full = RearTouchArea.toRaw(new float[]{0f, 0f, 1f, 1f});
        float[] edges = {prefs.getFloat("rear_input_l", full[0]), prefs.getFloat("rear_input_t", 0f),
                prefs.getFloat("rear_input_r", 1f), prefs.getFloat("rear_input_b", 1f)};
        if (!validRearInput(edges)) edges = full;
        return new RearInput(edges, prefs.getBoolean("camRight", false));
    }

    static void saveRearInputRegion(Context context, float[] edges, boolean cameraRight) throws IOException {
        if (!validRearInput(edges)) throw new IllegalArgumentException("Invalid rear input region");
        File path = rearInputFile(context);
        AtomicFile file = new AtomicFile(path);
        FileOutputStream output = file.startWrite();
        try {
            String region = Float.toString(edges[0]) + "," + edges[1] + "," + edges[2] + "," + edges[3]
                    + "," + (cameraRight ? "1" : "0") + "\n";
            output.write(region.getBytes(StandardCharsets.US_ASCII));
            output.getFD().sync();
            file.finishWrite(output);
            if (!region.equals(new String(file.readFully(), StandardCharsets.US_ASCII))) {
                throw new IOException("Cannot verify rear input region");
            }
        } catch (IOException error) {
            file.failWrite(output);
            throw error;
        }
    }

    private static boolean validRearInput(float[] r) {
        return r[0] >= 0 && r[1] >= 0 && r[2] <= 1 && r[3] <= 1
            && r[2] - r[0] >= 0.0099f && r[3] - r[1] >= 0.0199f;
    }

    private static float[] valid(Context c, float[] r) {
        boolean landscape = landscape(c);
        return r[0] >= 0 && r[1] >= 0 && r[2] > r[0] && r[3] > r[1]
            && r[2] <= (landscape ? 2608 : 1200) && r[3] <= (landscape ? 1200 : 2608)
            ? r : null;
    }
}
