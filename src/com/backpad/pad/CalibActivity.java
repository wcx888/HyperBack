package com.backpad.pad;

import android.app.Activity;
import android.content.SharedPreferences;
import android.graphics.Color;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.widget.Button;
import android.widget.LinearLayout;
import android.widget.TextView;

import java.io.BufferedReader;
import java.io.File;
import java.io.FileOutputStream;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.io.OutputStream;

/**
 * 方向校准页：两步（先向上划、再向右划），用两次原始手势向量反推 2x2 变换矩阵。
 * 结果写入 SharedPreferences，供 MainActivity 传给 root 助手。
 */
public class CalibActivity extends Activity {

    private static final String PREFS = "backpad";

    private TextView status;
    private Button start;
    private final Handler ui = new Handler(Looper.getMainLooper());
    private int step = 1;
    private boolean land = false;
    private float[] d1 = null;

    @Override
    protected void onCreate(Bundle b) {
        super.onCreate(b);

        LinearLayout root = new LinearLayout(this);
        root.setOrientation(LinearLayout.VERTICAL);
        root.setBackgroundColor(0xfff6f6f8);
        root.setPadding(dp(20), dp(28), dp(20), dp(20));

        TextView title = new TextView(this);
        title.setText("方向校准");
        title.setTextColor(0xff17171a);
        title.setPadding(0,0,0,dp(18));
        title.setTextSize(28);
        root.addView(title);

        TextView tip = new TextView(this);
        tip.setText("选择屏幕方向，按提示在背屏上滑动两次。\n\n1    朝当前画面的上方滑动\n2    朝当前画面的右侧滑动\n\n每步限时 25 秒，完成后自动保存。");
        tip.setPadding(dp(18),dp(18),dp(18),dp(18));
        android.graphics.drawable.GradientDrawable bg=new android.graphics.drawable.GradientDrawable();
        bg.setColor(Color.WHITE);
        bg.setCornerRadius(dp(20));
        tip.setBackground(bg);
        tip.setTextColor(0xff45454a);
        tip.setTextSize(15);
        tip.setLineSpacing(dp(3),1);
        root.addView(tip);

        status = new TextView(this);
        status.setText("准备就绪");
        status.setTextColor(0xff1765da);
        status.setTextSize(14);
        status.setPadding(0, dp(16), 0, dp(16));
        root.addView(status);

        LinearLayout row = new LinearLayout(this);
        row.setOrientation(LinearLayout.HORIZONTAL);
        Button btPort = new Button(this);
        btPort.setText("校准竖屏");
        btPort.setOnClickListener(new View.OnClickListener() {
            @Override public void onClick(View v) { land = false; begin(); }
        });
        Button btLand = new Button(this);
        btLand.setText("校准横屏");
        btLand.setOnClickListener(new View.OnClickListener() {
            @Override public void onClick(View v) { land = true; begin(); }
        });
        row.addView(btPort, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
        row.addView(btLand, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
        root.addView(row);

        start = new Button(this);
        start.setVisibility(View.GONE);
        start.setOnClickListener(new View.OnClickListener() {
            @Override public void onClick(View v) { runStep(); }
        });
        root.addView(start);

        Button close = new Button(this);
        close.setText("返回");
        close.setOnClickListener(new View.OnClickListener() {
            @Override public void onClick(View v) { finish(); }
        });
        root.addView(close);

        for (Button btn:new Button[]{btLand,btPort,start,close}) {
            btn.setBackgroundTintList(android.content.res.ColorStateList.valueOf(btn==start?0xff1765da:0xffffffff));
            btn.setTextColor(btn==start?Color.WHITE:0xff1765da);
            btn.setMinHeight(dp(52));
        }
        android.widget.ScrollView scroller=new android.widget.ScrollView(this);
        scroller.setBackgroundColor(0xfff6f6f8);
        scroller.addView(root);
        getWindow().setStatusBarColor(0xfff6f6f8);
        getWindow().setNavigationBarColor(0xfff6f6f8);
        getWindow().getDecorView().setSystemUiVisibility(0x2010);
        setContentView(scroller);
    }

    private void begin() {
        if (!start.isEnabled()) return;
        step = 1;
        d1 = null;
        status.setText(land
                ? "横屏校准：请先把手机横过来（像打游戏那样），再点下面的按钮"
                : "竖屏校准：手机保持竖直握持");
        start.setVisibility(View.VISIBLE);
        start.setText("开始第 1 步：朝你看到的屏幕上方划");
        start.setEnabled(true);
    }

    private void runStep() {
        final int cur = step;
        start.setEnabled(false);
        status.setText(cur == 1 ? "请现在朝你看到的【屏幕上方】缓慢划…（25 秒）"
                                : "请现在朝你看到的【屏幕右方】缓慢划…（25 秒）");

        new Thread(new Runnable() {
            @Override public void run() {
                float[] v = collectGesture();
                if (v == null) {
                    ui.post(new Runnable() { @Override public void run() {
                        status.setText("没抓到滑动，请重试这一步");
                        start.setEnabled(true);
                    }});
                    return;
                }
                if (cur == 1) {
                    d1 = v;
                    step = 2;
                    ui.post(new Runnable() { @Override public void run() {
                        status.setText("第 1 步完成 ✓");
                        start.setText("开始第 2 步：朝手机右侧划");
                        start.setEnabled(true);
                    }});
                } else {
                    float[] m = solve(d1, v);
                    if (m == null) {
                        ui.post(new Runnable() { @Override public void run() {
                            status.setText("两次方向太接近（夹角太小），请重新校准");
                            step = 1;
                            d1 = null;
                            start.setText("重新开始第 1 步");
                            start.setEnabled(true);
                        }});
                        return;
                    }
                    save(m);
                    ui.post(new Runnable() { @Override public void run() {
                        status.setText((land ? "横屏" : "竖屏") + "校准完成 ✓ 已保存\n矩阵 = ["
                                + fmt(m[0]) + ", " + fmt(m[1]) + " ; "
                                + fmt(m[2]) + ", " + fmt(m[3]) + "]");
                        start.setText("重新校准");
                        step = 1;
                        d1 = null;
                        start.setEnabled(true);
                    }});
                }
            }
        }).start();
    }

    private float[] collectGesture() {
        try {
            File dex = new File(getFilesDir(), "calibration.dex");
            copyAsset("helper.dex", dex.getAbsolutePath());
            File sh = new File(getFilesDir(), "cal.sh");
            String cmd = "export CLASSPATH=" + dex.getAbsolutePath() + "\n"
                    + "chmod 644 " + dex.getAbsolutePath() + "\n"
                    + "for event in /sys/class/input/event*; do\n"
                    + "  if [ \"$(cat \"$event/device/name\" 2>/dev/null)\" = Xiaomi_Touch_Input_1 ]; then\n"
                    + "    exec app_process /system/bin com.backpad.Calibrate /dev/input/${event##*/} 25\n"
                    + "  fi\ndone\nexit 1\n";
            FileOutputStream out = new FileOutputStream(sh);
            out.write(cmd.getBytes("UTF-8"));
            out.close();
            Process p = Runtime.getRuntime().exec(new String[]{"su", "-c", "sh " + sh.getAbsolutePath()});
            BufferedReader br = new BufferedReader(new InputStreamReader(p.getInputStream()));
            String line;
            while ((line = br.readLine()) != null) {
                if (line.contains("GESTURE")) {
                    String[] t = line.trim().split("\\s+");
                    return new float[]{Float.parseFloat(t[2]), Float.parseFloat(t[3])};
                }
            }
        } catch (Exception ignored) { }
        return null;
    }

    /**
     * 两次手势向量 → 变换矩阵。
     * 向上划的向量应映射到 (0,-1)，向右划应映射到 (1,0)：
     *   M = T * D^-1,  T = [[0,1],[-1,0]],  D = [d1n d2n]
     */
    private static float[] solve(float[] d1, float[] d2) {
        double l1 = Math.hypot(d1[0], d1[1]);
        double l2 = Math.hypot(d2[0], d2[1]);
        if (l1 < 1e-3 || l2 < 1e-3) return null;
        double a1 = d1[0] / l1, b1 = d1[1] / l1;
        double a2 = d2[0] / l2, b2 = d2[1] / l2;
        double det = a1 * b2 - a2 * b1;
        if (Math.abs(det) < 0.5) return null;      // 两次方向夹角 < 30° 视为无效
        float[] raw = new float[]{
                (float) (-b1 / det), (float) (a1 / det),
                (float) (-b2 / det), (float) (a2 / det)
        };
        return quantize(raw);
    }

    /**
     * 把矩阵吸附到最近的 90° 正交矩阵（4 旋转 × 2 镜像，共 8 个）。
     * 手势划不直会带来 0.05~0.2 的斜噪，吸附后方向精确，且不会累积漂移。
     */
    private static float[] quantize(float[] m) {
        float[][] cand = {
                {1, 0, 0, 1}, {-1, 0, 0, 1}, {1, 0, 0, -1}, {-1, 0, 0, -1},
                {0, 1, -1, 0}, {0, -1, 1, 0}, {0, 1, 1, 0}, {0, -1, -1, 0}
        };
        float[] best = cand[0];
        double bestErr = Double.MAX_VALUE;
        for (float[] c : cand) {
            double err = 0;
            for (int i = 0; i < 4; i++) {
                double d = m[i] - c[i];
                err += d * d;
            }
            if (err < bestErr) { bestErr = err; best = c; }
        }
        return best;
    }

    private void save(float[] m) {
        SharedPreferences.Editor e = getSharedPreferences(PREFS, MODE_PRIVATE).edit();
        if (land) {
            e.putBoolean("hasLMat", true)
             .putFloat("l0", m[0]).putFloat("l1", m[1])
             .putFloat("l2", m[2]).putFloat("l3", m[3]);
        } else {
            e.putBoolean("hasMat", true)
             .putFloat("m0", m[0]).putFloat("m1", m[1])
             .putFloat("m2", m[2]).putFloat("m3", m[3]);
        }
        e.apply();
    }

    private void copyAsset(String name, String dest) throws Exception {
        InputStream in = getAssets().open(name);
        OutputStream out = new FileOutputStream(new File(dest));
        byte[] buf = new byte[8192];
        int n;
        while ((n = in.read(buf)) > 0) out.write(buf, 0, n);
        out.close();
        in.close();
    }

    private static String fmt(float v) {
        return String.format(java.util.Locale.US, "%.2f", v);
    }

    private int dp(int v) {
        return Math.round(v * getResources().getDisplayMetrics().density);
    }
}
