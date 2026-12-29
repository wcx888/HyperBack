package com.backpad.pad;

import android.os.Build;

/** Converts between the touchable rear surface drawn by the editor and driver coordinates. */
final class RearTouchArea {
    private static final float RAW_WIDTH = 976f;
    private static final float RAW_HEIGHT = 596f;

    // On Xiaomi 17 Pro Max the driver includes the strip beside the touchable surface.
    private static final float LEFT = "popsicle".equals(Build.DEVICE) ? 300f / RAW_WIDTH : 0f;
    private static final float WIDTH = 1f - LEFT;

    private RearTouchArea() { }

    static float cameraRatio() { return LEFT / WIDTH; }
    static int width() { return Math.round(RAW_WIDTH * WIDTH); }
    static int height() { return Math.round(RAW_HEIGHT); }
    static float aspect() { return (RAW_WIDTH * WIDTH) / RAW_HEIGHT; }

    static float[] toRaw(float[] edges) {
        return new float[]{LEFT + edges[0] * WIDTH, edges[1],
                LEFT + edges[2] * WIDTH, edges[3]};
    }

    static float[] toPreview(float[] edges) {
        float left = clamp((edges[0] - LEFT) / WIDTH);
        float right = clamp((edges[2] - LEFT) / WIDTH);
        return new float[]{left, edges[1], right, edges[3]};
    }

    private static float clamp(float value) {
        return Math.max(0f, Math.min(1f, value));
    }
}
