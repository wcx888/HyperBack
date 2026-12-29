package com.backpad.pad;

import android.content.Context;
import android.content.SharedPreferences;

import org.json.JSONArray;
import org.json.JSONObject;

/** 配置管理：每个配置 = 名称 + 区域(屏幕像素) + 绑定应用包名 */
public final class Profiles {

    private static final String GAME_ID = "honor_minimap";

    static float[] minimap() {
        return new float[]{24, 24, 384, 384};
    }

    static boolean isGame(Context context) {
        return "honor_stick".equals(Prefs.profileId(context)) || GAME_ID.equals(Prefs.profileId(context));
    }

    static void selectGame(Context context, boolean stick) {
        String preset = stick ? "honor_stick" : GAME_ID;
        java.util.List<P> profiles = all(context);
        int index = 0;
        while (index < profiles.size() && !preset.equals(profiles.get(index).id)) index++;
        if (index == profiles.size()) {
            // Keep the unnamed default reachable when creating the first game preset.
            SharedPreferences prefs = sp(context);
            if (profiles.isEmpty() && (prefs.contains("profile_default_land_hasDstPx")
                    || prefs.contains("profile_default_land_stick_enabled") || prefs.contains("profile_default_port_stick_enabled")
                    || prefs.contains("profile_default_port_hasDstPx") || prefs.getBoolean("hasDstPx", false))) {
                P existing = new P("默认配置", "", 0, 0, 0, 0);
                existing.id = "default";
                if (sp(context).getBoolean("hasDstPx", false)) {
                    existing.l = sp(context).getFloat("dpx_l", 0);
                    existing.t = sp(context).getFloat("dpx_t", 0);
                    existing.r = sp(context).getFloat("dpx_r", 0);
                    existing.b = sp(context).getFloat("dpx_b", 0);
                }
                profiles.add(existing);
                index++;
            }
            float[] r = minimap();
            P game = new P(stick ? "王者摇杆" : "王者小地图", "com.tencent.tmgp.sgame", r[0], r[1], r[2], r[3]);
            game.id = preset;
            profiles.add(game);
            saveAll(context, profiles);
            sp(context).edit().putFloat("profile_" + preset + "_land_target_ratio", 1f).apply();
        }
        sp(context).edit().putInt(KEY_ACTIVE, index).putBoolean("orientation_"+preset,true).putBoolean("editLandscape", true).apply();
    }

    public static final String KEY = "profiles_json";
    public static final String KEY_ACTIVE = "profile_active";

    public static class P {
        public String id = java.util.UUID.randomUUID().toString();
        public String name;
        public String pkg;      // 绑定应用，空=通用
        public float l, t, r, b;

        P(String name, String pkg, float l, float t, float r, float b) {
            this.name = name; this.pkg = pkg;
            this.l = l; this.t = t; this.r = r; this.b = b;
        }

        public float[] rect() { return new float[]{l, t, r, b}; }

        public String describe() {
            return (int) l + "," + (int) t + " → " + (int) r + "," + (int) b
                    + "   尺寸 " + (int) (r - l) + "×" + (int) (b - t);
        }
    }

    private static SharedPreferences sp(Context c) {
        return c.getSharedPreferences(Prefs.NAME, 0);
    }

    public static java.util.List<P> all(Context c) {
        java.util.List<P> out = new java.util.ArrayList<>();
        String s = sp(c).getString(KEY, "");
        try {
            JSONArray a = new JSONArray(s);
            for (int i = 0; i < a.length(); i++) {
                JSONObject o = a.getJSONObject(i);
                out.add(new P(o.optString("name", "配置" + i),
                        o.optString("pkg", ""),
                        (float) o.optDouble("l", 0), (float) o.optDouble("t", 0),
                        (float) o.optDouble("r", 0), (float) o.optDouble("b", 0)));
                out.get(out.size()-1).id = o.optString("id", "legacy_" + i);
            }
        } catch (Throwable ignored) { }
        return out;
    }

    public static void saveAll(Context c, java.util.List<P> list) {
        JSONArray a = new JSONArray();
        try {
            for (P p : list) {
                JSONObject o = new JSONObject();
                o.put("id", p.id);
                o.put("name", p.name);
                o.put("pkg", p.pkg == null ? "" : p.pkg);
                o.put("l", p.l); o.put("t", p.t); o.put("r", p.r); o.put("b", p.b);
                a.put(o);
            }
        } catch (Throwable ignored) { }
        sp(c).edit().putString(KEY, a.toString()).apply();
    }

    public static int activeIndex(Context c) {
        return sp(c).getInt(KEY_ACTIVE, 0);
    }

    public static void setActive(Context c, int i) {
        java.util.List<P> profiles = all(c);
        if (i < 0 || i >= profiles.size()) return;
        sp(c).edit().putInt(KEY_ACTIVE, i).putBoolean("editLandscape",
                sp(c).getBoolean("orientation_"+profiles.get(i).id,true)).apply();
    }

    public static P active(Context c) {
        java.util.List<P> l = all(c);
        int i = activeIndex(c);
        if (i < 0 || i >= l.size()) return null;
        return l.get(i);
    }

    public static void updateActiveRect(Context c, float[] r) {
        if (!Prefs.landscape(c)) return;
        java.util.List<P> list = all(c);
        int index = activeIndex(c);
        if (index < 0 || index >= list.size()) return;
        P p = list.get(index);
        p.l = r[0]; p.t = r[1]; p.r = r[2]; p.b = r[3];
        saveAll(c, list);
    }

    /** 把绑定应用的配置表写成 native 可读的文件，实现按应用自动切换 */
    public static String writeTable(Context c) {
        StringBuilder sb = new StringBuilder();
        float[] def = Prefs.loadDstPx(c);
        for (P p : all(c)) {
            if (p.r - p.l < 20 || p.b - p.t < 20) continue;
            if (p.pkg == null || p.pkg.isEmpty()) continue;
            String key = p.pkg;
            sb.append(key).append('|')
              .append((int) p.l).append(',').append((int) p.t).append(',')
              .append((int) p.r).append(',').append((int) p.b).append('\n');
        }
        if (def != null) {
            sb.append("*|")
              .append((int) def[0]).append(',').append((int) def[1]).append(',')
              .append((int) def[2]).append(',').append((int) def[3]).append('\n');
        }
        return sb.toString();
    }
}
