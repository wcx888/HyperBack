package dev.hyperback.gestures;

import android.content.Context;
import java.io.*;
import java.nio.charset.StandardCharsets;

final class Diagnostics {
    static final String[] SCOPES = {"系统框架","系统界面","超级小爱","手机管家","背屏中心","系统桌面"};
    private static final String[] RESTART = {
        "reboot", "pid=$(pidof com.android.systemui); test -n \"$pid\" && kill -TERM $pid",
        "am force-stop --user current com.miui.voiceassist",
        "am force-stop --user current com.miui.securitycenter",
        "pid=$(pidof com.xiaomi.subscreencenter); test -n \"$pid\" && kill -TERM $pid",
        "am force-stop --user current com.miui.home"
    };

    private Diagnostics() {}

    static void record(Context app,String message) {
        if (!Config.preferences(app).getBoolean("record_logs",false)) return;
        try {
            File file = new File(app.getFilesDir(),"hyperback.log");
            try (FileOutputStream out = new FileOutputStream(file,file.length()<131072)) {
                out.write((new java.text.SimpleDateFormat("MM-dd HH:mm:ss",java.util.Locale.ROOT)
                        .format(new java.util.Date())+"  "+message+"\n").getBytes(StandardCharsets.UTF_8));
            }
        } catch (IOException error) { android.util.Log.w("HyperBack","App log",error); }
    }

    static String appLog(Context app) throws IOException {
        File file = new File(app.getFilesDir(),"hyperback.log");
        return file.isFile() ? java.nio.file.Files.readString(file.toPath()) : "暂无应用日志。";
    }

    static String xposedLog() throws Exception {
        String output = root("if ls /data/adb/lspd/log/modules*.log >/dev/null 2>&1; then "
                + "grep -hF 'dev.hyperback.gestures' /data/adb/lspd/log/modules*.log | tail -n 300; fi");
        return output.isBlank() ? "未找到本模块的 LSPosed 日志。" : output;
    }

    static String systemGameLog() throws Exception {
        String output = root("logcat -d -b main -b system -b crash -v threadtime -t 2500 -s HyperBackGameRatio:I Watchdog:W");
        return output.isBlank() ? "未找到本次启动的游戏比例或系统看门狗日志。" : output;
    }

    static String navigationState() throws Exception {
        return root("printf 'navigation_mode='; settings get secure navigation_mode; "
                + "printf 'force_fsg_nav_bar='; settings get global force_fsg_nav_bar; "
                + "dumpsys input | grep -m 1 'InputFilterEnabled'; "
                + "dumpsys input | grep -E 'GestureStub(Left|Right|Home)' | head -n 9; "
                + "logcat -d -b main -b system -s HyperBack:I | grep -E 'mBack:|Corner gesture|Corner window' | tail -n 24; true");
    }

    static void restart(int index) throws Exception {
        if (index < 0 || index >= RESTART.length) throw new IllegalArgumentException("未知作用域");
        root(RESTART[index]);
    }

    static String root(String command) throws Exception {
        Process process = new ProcessBuilder("su","-c",command).redirectErrorStream(true).start();
        ByteArrayOutputStream output = new ByteArrayOutputStream();
        Thread reader = new Thread(() -> {
            try (InputStream input = process.getInputStream()) {
                byte[] buffer = new byte[4096];
                for (int n; (n=input.read(buffer)) != -1;) {
                    int keep = Math.min(n,262144-output.size());
                    if (keep > 0) output.write(buffer,0,keep);
                }
            } catch (IOException ignored) {}
        },"HyperBack root output");
        reader.setDaemon(true);
        reader.start();
        try {
            if (!process.waitFor(25,java.util.concurrent.TimeUnit.SECONDS))
                throw new IOException("Root 请求超时");
            reader.join(1000);
            String result = output.toString("UTF-8").trim();
            if (process.exitValue()!=0) throw new IOException(result.isEmpty()?"Root 未授权或操作失败":result);
            return result;
        } finally { process.destroy(); }
    }
}
