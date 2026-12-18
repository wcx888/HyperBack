package dev.hyperback.gestures;

import android.content.SharedPreferences;
import android.view.KeyEvent;

final class Bindings {
    static final String[] ZONES = {"左侧", "中央", "右侧", "整条"};
    static final int TAP = 0, DOUBLE = 1, HOLD = 2, SWIPE_DOWN = 3, COUNT = 4;
    static final String[] GESTURES = {"单击", "双击", "长按", "向下滑动"};
    static final String[] ACTIONS = {"无动作", "返回", "回桌面", "最近任务", "展开通知栏", "打开控制中心", "音量加", "音量减", "播放或暂停", "上一曲", "下一曲", "手电筒", "系统单手模式", "左下小屏", "右下小屏", "打开应用…", "唤起超级小爱", "小爱按住说话（试验）", "锁屏", "系统默认",
            "微信付款码", "微信扫一扫", "支付宝付款码", "支付宝扫一扫", "打开微信小程序…", "打开应用内页面…"};
    static final int NOTIFICATIONS = -1;
    static final int QUICK_SETTINGS = -2;
    static final int TORCH = -3, ONE_HAND = -4, LEFT_CORNER = -5, RIGHT_CORNER = -6, APP = -7, ASSIST = -8, PTT = -9, LOCK = -10, SYSTEM = -11;
    static final int WECHAT_PAY = -12, WECHAT_SCAN = -13, ALIPAY_PAY = -14, ALIPAY_SCAN = -15,
            MINI_PROGRAM = -16, APP_PAGE = -17;
    static final int[] KEYS = {0, KeyEvent.KEYCODE_BACK, KeyEvent.KEYCODE_HOME, KeyEvent.KEYCODE_APP_SWITCH,
            NOTIFICATIONS, QUICK_SETTINGS, KeyEvent.KEYCODE_VOLUME_UP, KeyEvent.KEYCODE_VOLUME_DOWN,
            KeyEvent.KEYCODE_MEDIA_PLAY_PAUSE, KeyEvent.KEYCODE_MEDIA_PREVIOUS, KeyEvent.KEYCODE_MEDIA_NEXT, TORCH, ONE_HAND, LEFT_CORNER, RIGHT_CORNER, APP, ASSIST, PTT, LOCK, SYSTEM,
            WECHAT_PAY, WECHAT_SCAN, ALIPAY_PAY, ALIPAY_SCAN, MINI_PROGRAM, APP_PAGE};
    static final int SYSTEM_INDEX = 19;
    static boolean needsTarget(int code) { return code == APP || code == APP_PAGE || code == MINI_PROGRAM; }
    static String key(int zone, int gesture) { return "binding_" + zone + "_" + gesture; }
    static int index(SharedPreferences prefs, int zone, int gesture) {
        int fallback = gesture == TAP ? 1 : gesture == HOLD ? 3 : gesture == SWIPE_DOWN ? SYSTEM_INDEX : 0;
        if (gesture == SWIPE_DOWN && zone != 3) fallback = prefs.getInt(key(3,gesture),fallback);
        if (zone == 3 && gesture != SWIPE_DOWN) fallback = prefs.getInt(key(1, gesture), fallback);
        if (fallback < 0 || fallback >= KEYS.length) fallback = 0;
        int value = prefs.getInt(key(zone, gesture), fallback);
        int index = value >= 0 && value < KEYS.length ? value : fallback;
        return available(index,gesture) ? index : fallbackFor(gesture);
    }
    private static int fallbackFor(int gesture) { return gesture == SWIPE_DOWN ? SYSTEM_INDEX : 0; }
    static boolean available(int index,int gesture) {
        int code = KEYS[index];
        if (gesture == SWIPE_DOWN) return code == SYSTEM || code == ONE_HAND || code == LEFT_CORNER || code == RIGHT_CORNER || code == 0;
        return code != ONE_HAND && code != LEFT_CORNER && code != RIGHT_CORNER && (code != PTT || gesture == HOLD);
    }
    static String cornerKey(int zone) { return "corner_swipe_" + zone; }
    static int cornerIndex(SharedPreferences prefs,int zone) {
        int index = prefs.getInt(cornerKey(zone),SYSTEM_INDEX);
        return index>=0 && index<KEYS.length && available(index,SWIPE_DOWN) ? index : SYSTEM_INDEX;
    }
    static int[] keys(SharedPreferences prefs) {
        int[] result = new int[3*COUNT];
        boolean regions = prefs.getBoolean("regions",false);
        boolean taps = prefs.getBoolean("tap",true);
        boolean corners = prefs.getBoolean("corner_regions",false);
        for (int zone = 0; zone < 3; zone++) {
            for (int gesture = 0; gesture < SWIPE_DOWN; gesture++)
                result[zone*COUNT+gesture] = taps ? KEYS[index(prefs,regions ? zone : 3,gesture)] : SYSTEM;
            result[zone*COUNT+SWIPE_DOWN] = corners ? KEYS[cornerIndex(prefs,zone)] : SYSTEM;
        }
        return result;
    }
    static boolean hasSystemDefault(int[] keys,int gesture) {
        for (int zone=0; zone<3; zone++)
            if (keys[zone*COUNT+gesture]==SYSTEM) return true;
        return false;
    }
}
