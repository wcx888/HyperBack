package com.backpad.pad;

import android.content.*;
import android.os.Handler;
import android.os.Looper;
import java.io.*;
import java.util.concurrent.*;
import java.util.function.Consumer;

/** One serialized owner for the settings row, editor and QS tile. */
final class MappingEngine extends ContextWrapper {
    static final ExecutorService commands = Executors.newSingleThreadExecutor();
    static final Handler ui = new Handler(Looper.getMainLooper());
    private static final String PREFS = Prefs.NAME, CURRENT_SESSION = "running_selection";
    private static final java.util.Set<Runnable> observers = new java.util.HashSet<>();
    static boolean busy, running, checking;
    static String error = "";
    final SharedPreferences sp;

    MappingEngine(Context context) {
        super(context.getApplicationContext());
        sp = getSharedPreferences(PREFS, MODE_PRIVATE);
    }

    static void listen(Runnable observer) { observers.add(observer); observer.run(); }
    static void forget(Runnable observer) { observers.remove(observer); }
    static void refresh() {
        for (Runnable listener : new java.util.ArrayList<>(observers)) listener.run();
    }
    boolean pending() { return sp.contains(CURRENT_SESSION); }
    String session() { return sp.getString(CURRENT_SESSION, ""); }
    String name() {
        Profiles.P profile = Profiles.active(this);
        return profile == null ? "默认配置" : profile.name;
    }
    String selectionLabel() {
        return name() + (Prefs.landscape(this) ? " · 横屏" : " · 竖屏")
                + (Stick.enabled(this) ? " · 摇杆" : " · 区域") + " · " + sensitivity() + "%";
    }
    int sensitivity() {
        return Math.max(20, Math.min(300, sp.getInt(sensitivityKey(), Stick.enabled(this) ? 100 : sp.getInt("sensPct", 100))));
    }
    String signature() {
        float[] r = activeTarget();
        return Prefs.prefix(this) + selectionLabel() + (r == null ? "" : rect4(r))
                + (Stick.enabled(this) ? Stick.load(this).arguments() : "");
    }
    boolean changed() { return running && !signature().equals(sp.getString("session_args", "")); }
    void check() {
        if (busy || checking) return;
        if (!pending()) { running = false; error = ""; refresh(); return; }
        checking = true;
        refresh();
        commands.execute(() -> {
            int code = stopMapping("recover");
            ui.post(() -> {
                checking = false;
                running = code == STILL_RUNNING;
                error = running || code == 0 ? "" : stopResult(code);
                refresh();
            });
        });
    }
    void toggle() { execute(!pending() && !running, null); }
    void execute(boolean start, Consumer<Boolean> done) {
        if (busy || checking) return;
        if (start && activeTarget() == null) {
            android.widget.Toast.makeText(this,"请先选择主屏目标区域",0).show();
            return;
        }
        busy = true;
        error = "";
        refresh();
        commands.execute(() -> {
            String message;
            try {
                if (start) message = startSession();
                else {
                    int code = stopMapping("stop");
                    message = code == 0 ? "" : stopResult(code);
                }
            }
            catch (RuntimeException e) {
                android.util.Log.e("BackPad","Mapping failed",e);
                message = "无法应用配置，请检查选区和 Root 权限";
            }
            boolean active = pending() && (start && message.isEmpty() || helperRunning());
            String result = message;
            ui.post(() -> {
                busy = false;
                running = active;
                boolean ok = result.isEmpty() && active == start;
                error = ok ? "" : result.isEmpty() ? "映射已退出，请查看诊断日志" : result;
                refresh();
                if (!ok) android.widget.Toast.makeText(this,error,1).show();
                if (done != null) done.accept(ok);
            });
        });
    }
    private String startSession() {
        final float[] rect = activeTarget();
        if (rect == null) return "请先选择主屏目标区域";
        File binary = new File(getApplicationInfo().nativeLibraryDir, "libbackpad_input.so");
        if (!binary.canExecute()) return "未找到可执行的映射组件，请检查 ARM64 安装包";
        String signature = signature();
        String helperDex = new File(getFilesDir(),"helper.dex").getAbsolutePath();
        String helperSh = new File(getFilesDir(),"run.sh").getAbsolutePath();
        int sensPct = sensitivity();
        float[] mat, matLand;
        mat = sp.getBoolean("hasMat", false)
                ? new float[]{sp.getFloat("m0", 1f), sp.getFloat("m1", 0f),
                              sp.getFloat("m2", 0f), sp.getFloat("m3", 1f)}
                : null;
        matLand = sp.getBoolean("hasLMat", false)
                ? new float[]{sp.getFloat("l0", 1f), sp.getFloat("l1", 0f),
                              sp.getFloat("l2", 0f), sp.getFloat("l3", 1f)}
                : null;
        File rearRegion = Prefs.rearInputFile(this);
        if (!rearRegion.exists()) {
            Prefs.RearInput saved = Prefs.loadRearInput(this);
            try {
                Prefs.saveRearInputRegion(this, saved.edges, saved.cameraRight);
            } catch (java.io.IOException error) {
                throw new IllegalStateException("无法准备背屏选框",error);
            }
        }
        boolean landscape = Prefs.landscape(this);
        String rotation = landscape ? "1" : "0";
        String session = selectionLabel();
        float[] calibration = landscape && matLand != null ? matLand : mat;
        String matrix = calibration == null ? "-1,0,0,1" : rect4(calibration);
        String stickArg = "";
        if (Stick.enabled(this)) {
            stickArg = Stick.load(this).arguments();
            // Landscape calibration produces visual deltas. If absent, rotate portrait deltas.
            if (landscape && matLand == null) matrix = mat == null ? "0,1,1,0"
                    : rect4(new float[]{mat[2], mat[3], -mat[0], -mat[1]});
        }
        String arguments = stickArg + " --mat " + matrix + " --sens " + f(sensPct / 100f)
            + " --rear-region " + shellPath(rearRegion.getAbsolutePath())
            + " --dstpx " + (int) rect[0] + "," + (int) rect[1] + ","
            + (int) rect[2] + "," + (int) rect[3]
            + " --rotfix " + rotation + " --landmode " + rotation + " --porton 1"
            + " --rear-probe " + shellPath(rearProbeFile().getAbsolutePath());
        if (!signature.equals(signature())) return "配置已变更，请重新启动";
        int prepared = stopMapping("prepare");
        if (prepared != 0) {
            if (prepared == RESET_FAILED || prepared == STOP_TIMEOUT) return stopResult(prepared);
            return "无法准备映射，请检查 Root 授权";
        }
        boolean started = false;
        try {
            copyAsset("helper.dex", helperDex);
            copyAsset("start-mapping.sh", helperSh);
            java.nio.file.Files.deleteIfExists(rearProbeFile().toPath());
            File mappingLog = new File(getFilesDir(), "backpad.log");
            if (!mappingLog.exists() && !mappingLog.createNewFile())
                throw new java.io.IOException("Cannot create mapping log");
            String command = "sh " + shellPath(helperSh) + " " + shellPath(helperDex)
                + " " + shellPath(binary.getAbsolutePath()) + " " + shellPath(mappingLog.getAbsolutePath()) + arguments;
            // Persist the pending cleanup before the helper can override display power.
            if (!sp.edit().putString(CURRENT_SESSION, session).putString("session_args", signature).commit())
                throw new IOException("Cannot record session");
            started = runRoot(command, 12) && helperRunning();
        } catch (Exception error) {
            android.util.Log.e("BackPad", "Mapping start failed", error);
            if (!pending()) return "无法准备映射文件，请检查存储空间";
        }
        int cleanup = started ? 0 : stopMapping("stop");
        return started ? "" : cleanup == 0 ? "启动失败，请检查 Root 和诊断日志" : "启动失败。" + stopResult(cleanup);
    }

    private File rearProbeFile() {
        return new File(getFilesDir(), "rear-probe.flag");
    }

    private boolean helperRunning() {
        try {
            Process process = new ProcessBuilder("su", "-c",
                "pidof libbackpad_input.so >/dev/null && ps -A -o ARGS | grep -q '^app_process /system/bin com.backpad.RearMap '")
                .redirectErrorStream(true).start();
            if (!process.waitFor(4, java.util.concurrent.TimeUnit.SECONDS)) {
                process.destroy();
                return false;
            }
            return process.exitValue() == 0;
        } catch (Exception error) { return false; }
    }

    boolean runRoot(String command, long seconds) {
        return runRootResult(command, seconds) == 0;
    }

    private int runRootResult(String command, long seconds) {
        Process process = null;
        try {
            process = new ProcessBuilder("su", "-c", command).redirectErrorStream(true)
                .redirectOutput(new File("/dev/null")).start();
            return process.waitFor(seconds, java.util.concurrent.TimeUnit.SECONDS)
                ? process.exitValue() : -1;
        } catch (Exception error) {
            return -1;
        } finally {
            if (process != null && process.isAlive()) process.destroy();
        }
    }

    private static String shellPath(String path) {
        return "'" + path.replace("'", "'\"'\"'") + "'";
    }

    // stop-mapping.sh distinguishes a stopped mapper from a failed display reset.
    private static final int STOP_TIMEOUT = 20;
    private static final int RESET_FAILED = 21;
    private static final int STILL_RUNNING = 22;

    private int stopMapping(String mode) {
        String script = new File(getFilesDir(), "stop-mapping.sh").getAbsolutePath();
        try {
            copyAsset("stop-mapping.sh", script);
        } catch (java.io.IOException error) {
            android.util.Log.e("BackPad", "Cannot prepare stop script", error);
            return -1;
        }
        int code = runRootResult("sh " + shellPath(script) + " " + mode, 9);
        if (code == 0) {
            getSharedPreferences(PREFS, MODE_PRIVATE).edit().remove(CURRENT_SESSION).remove("session_args").commit();
        } else if (code != STILL_RUNNING) {
            android.util.Log.w("BackPad", "Stop / rear reset failed: " + code);
        }
        return code;
    }

    private String stopResult(int code) {
        if (code == 0) return "映射已停止，背屏已恢复系统控制";
        if (code == RESET_FAILED) return "映射已停止，背屏恢复未确认，请到连接与诊断重试";
        return "未确认停止，请检查 Root 后重试";
    }

    private void copyAsset(String asset, String path) throws java.io.IOException {
        try (InputStream input = getAssets().open(asset);
             OutputStream output = new FileOutputStream(path)) {
            byte[] buffer = new byte[8192];
            int count;
            while ((count = input.read(buffer)) != -1) output.write(buffer, 0, count);
        }
    }

    float[] activeTarget() {
        return Stick.enabled(this) ? Stick.load(this).rect() : Prefs.loadDstPx(this);
    }

    private static String rect4(float[] r) {
        return f(r[0]) + "," + f(r[1]) + "," + f(r[2]) + "," + f(r[3]);
    }

    private static String f(float v) {
        return String.format(java.util.Locale.US, "%.4f", v);
    }

    String sensitivityKey() {
        return (Stick.enabled(this) ? "stick_sens_" : "sens_") + Prefs.profileId(this) + (Prefs.landscape(this) ? "_land" : "_port");
    }

}
