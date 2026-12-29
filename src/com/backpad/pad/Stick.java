package com.backpad.pad;

import android.content.Context;
import android.content.SharedPreferences;

/** A stick target is in visual main-screen pixels. Dead zone is in rear pixels. */
final class Stick {
    final int x, y, radius, dead;
    static final int MIN = 12, DEAD_MAX = 48;

    Stick(int x, int y, int radius, int dead) {
        this.x = x; this.y = y; this.radius = radius; this.dead = dead;
    }

    static Stick initial(boolean landscape) {
        return landscape ? new Stick(320, 906, 160, 8) : new Stick(300, 2170, 160, 8);
    }

    boolean valid(boolean land) {
        return radius >= MIN && radius <= 599 && dead >= 0 && dead <= DEAD_MAX
                && x >= radius && x < (land ? 2608 : 1200) - radius
                && y >= radius && y < (land ? 1200 : 2608) - radius;
    }

    float[] rect() { return new float[]{x - radius, y - radius, x + radius, y + radius}; }

    private static SharedPreferences prefs(Context c) { return c.getSharedPreferences(Prefs.NAME, 0); }
    private static String key(Context c) { return Prefs.prefix(c) + "stick_"; }
    static boolean enabled(Context c) { return prefs(c).getBoolean(key(c) + "enabled", false); }
    static void enable(Context c, boolean on) { prefs(c).edit().putBoolean(key(c) + "enabled", on).apply(); }

    static Stick load(Context c) {
        Stick def = initial(Prefs.landscape(c));
        String k = key(c);
        SharedPreferences p = prefs(c);
        Stick s = new Stick(p.getInt(k+"x", def.x), p.getInt(k+"y", def.y),
                p.getInt(k+"radius", def.radius), p.getInt(k+"dead", def.dead));
        return s.valid(Prefs.landscape(c)) ? s : def;
    }

    void save(Context c) {
        if (!valid(Prefs.landscape(c))) throw new IllegalArgumentException("Stick outside panel");
        String k = key(c);
        prefs(c).edit().putInt(k+"x", x).putInt(k+"y", y)
                .putInt(k+"radius", radius).putInt(k+"dead", dead).apply();
    }

    String arguments() { return " --stick " + x + "," + y + "," + radius + "," + dead; }
}
