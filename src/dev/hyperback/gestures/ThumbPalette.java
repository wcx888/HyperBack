package dev.hyperback.gestures;

import android.content.Context;
import android.content.SharedPreferences;
import android.graphics.PixelFormat;
import android.hardware.display.DisplayManager;
import android.os.Handler;
import android.os.Looper;
import android.view.Display;
import android.view.InputDevice;
import android.view.MotionEvent;
import android.view.View;
import android.view.WindowManager;
import android.widget.FrameLayout;

final class ThumbPalette {
    static final String ENABLED = "thumb_palette";
    static final String LEFT = "thumb_left", RIGHT = "thumb_right", AVOID_GAMES = "thumb_avoid_games";
    static final int[] CHOICES = {5,4,11,18,20,21,22,23,15,24,25,2,3,8,9,10};
    private static final int[] DEFAULTS = {21,22,11,5};
    static final int COUNT = DEFAULTS.length;
    static final int HONEYCOMB_COUNT = 7;
    static final String HONEYCOMB = "thumb_honeycomb";

    static int total(boolean honeycomb) { return COUNT + (honeycomb ? HONEYCOMB_COUNT : 0); }

    static String windowKey(int slot) { return "thumb_window_"+slot; }

    static String nameKey(int slot) { return "thumb_name_"+slot; }

    static String name(SharedPreferences prefs,int slot) {
        String custom = prefs.getString(nameKey(slot),"").strip();
        return custom.isEmpty() ? Bindings.ACTIONS[index(prefs,slot)].replace("…","") : custom;
    }

    static String key(int slot) { return "thumb_slot_"+slot; }

    static int index(SharedPreferences prefs,int slot) {
        int fallback = slot < COUNT ? DEFAULTS[slot] : CHOICES[slot-COUNT];
        int value = prefs.getInt(key(slot),fallback);
        for (int allowed : CHOICES) if (allowed == value) return value;
        return fallback;
    }

    interface Dispatch { void run(int action,String target,boolean freeform); }

    private record Setup(int width,int height,float density,int[] indices,String[] targets,
                         String[] names,int backCut,int bottomCut,int sides,boolean avoidGames,int windows) {}
    private record Selection(Setup setup,int side,int slot,ThumbFanLayout layout,int offset,float x,float y) {}

    private final Context context;
    private final Handler worker;
    private final Dispatch dispatch;
    private final Handler main = new Handler(Looper.getMainLooper());
    private volatile Setup setup;
    private volatile Selection selection;
    private boolean frameQueued;
    private boolean gameBlocked;
    private ThumbFanLayout layout;
    private final HoneycombGestureState honeycomb = new HoneycombGestureState();
    private int boardOffset;
    private final Runnable expire = this::cancel;
    private WindowManager window;
    private FrameLayout view;
    private ThumbGlass[] cards;
    private Setup renderedSetup;
    private int renderedSide;
    private ThumbFanLayout renderedLayout;
    private boolean readNativeMaterial;
    private float[] nativeMaterial;
    private Setup tracking;
    private int side,device;
    private long down;
    private float x0,y0;

    ThumbPalette(Context context,Handler worker,Dispatch dispatch) {
        this.context = context;
        this.worker = worker;
        this.dispatch = dispatch;
    }

    synchronized void configure(int width,int height,float density,int[] indices,String[] targets,
                                String[] names,int backCut,int bottomCut,int sides,boolean avoidGames,int windows) {
        setup = indices == null || targets == null || names == null
                || (indices.length != COUNT && indices.length != total(true))
                || indices.length != targets.length || indices.length != names.length
                ? null : new Setup(width,height,density,indices,targets,names,backCut,bottomCut,sides,avoidGames,windows);
        reset();
    }

    private synchronized void cancel() { reset(); }

    private void reset() {
        tracking = null;
        layout = null;
        boardOffset = 0;
        honeycomb.reset();
        show(null);
    }

    boolean configured() { return setup != null; }

    synchronized void pointer(MotionEvent event) {
        Setup config = setup;
        if (config == null || event.getDeviceId() < 0 || !event.isFromSource(InputDevice.SOURCE_TOUCHSCREEN)) return;
        int action = event.getActionMasked();
        float x = event.getRawX(), y = event.getRawY();
        float unit = config.density;
        if (action == MotionEvent.ACTION_DOWN) {
            reset();
            int edge = CornerRanges.paletteSide(x,y,config.width,config.height,unit,config.backCut,config.bottomCut);
            if (edge == 0 || (config.sides & (edge > 0 ? 1 : 2)) == 0) return;
            tracking = config;
            side = edge;
            device = event.getDeviceId();
            down = event.getDownTime();
            x0 = x;
            y0 = y;
            gameBlocked = config.avoidGames;
            if (config.avoidGames) {
                long gesture = down;
                worker.post(() -> checkGame(config,gesture));
            }
            return;
        }
        if (tracking != config || device != event.getDeviceId() || down != event.getDownTime()) return;
        if (action == MotionEvent.ACTION_CANCEL || action == MotionEvent.ACTION_POINTER_DOWN) {
            reset();
            return;
        }
        if (action == MotionEvent.ACTION_MOVE) {
            if (gameBlocked) return;
            if (selection == null) {
                float inward = side*(x-x0);
                float upward = y0-y;
                float major = Math.max(inward,upward), minor = Math.min(inward,upward);
                if (event.getEventTime()-down > 650 || inward < -8*unit || upward < -8*unit
                        || (major >= 25*unit && minor < major*.48f)) {
                    reset();
                    return;
                }
                if (minor < 18*unit || minor < major*.58f) return;
                layout = new ThumbFanLayout(side,config.width,config.height,unit,COUNT);
                main.removeCallbacks(expire);
                main.postDelayed(expire,3500);
            }
            if (config.indices.length > COUNT) {
                float distance = (float)Math.hypot(x-x0,y-y0);
                if (honeycomb.shouldEnter(distance,224*unit)) {
                    boardOffset = COUNT;
                    layout = new ThumbFanLayout((float)config.width,config.height,unit,side,HONEYCOMB_COUNT);
                } else if (honeycomb.shouldExit(distance,160*unit)) {
                    boardOffset = 0;
                    layout = new ThumbFanLayout(side,config.width,config.height,unit,COUNT);
                }
            }
            int slot = layout.selection(x,y);
            Selection previous = selection;
            if (previous == null || previous.slot != slot || previous.layout != layout)
                show(new Selection(config,side,slot,layout,boardOffset,x,y));
        } else if (action == MotionEvent.ACTION_UP) {
            int slot = selection == null ? -1 : layout.selection(x,y);
            int target = boardOffset+slot;
            reset();
            if (slot >= 0) worker.post(() -> {
                if (setup == config) dispatch.run(Bindings.KEYS[config.indices[target]],config.targets[target],
                        (config.windows & (1<<target)) != 0);
            });
        }
    }

    private void checkGame(Setup config,long gesture) {
        boolean isGame = false;
        try {
            var tasks = context.getSystemService(android.app.ActivityManager.class).getRunningTasks(1);
            if (!tasks.isEmpty() && tasks.get(0).topActivity != null) {
                var app = context.getPackageManager().getApplicationInfo(tasks.get(0).topActivity.getPackageName(),0);
                isGame = app.category == android.content.pm.ApplicationInfo.CATEGORY_GAME
                        || (app.flags & android.content.pm.ApplicationInfo.FLAG_IS_GAME) != 0;
            }
        } catch (android.content.pm.PackageManager.NameNotFoundException | RuntimeException ignored) {}
        synchronized (this) {
            if (tracking != config || gesture != down) return;
            if (isGame) reset();
            else gameBlocked = false;
        }
    }

    private void show(Selection next) {
        if (selection == next) return;
        selection = next;
        if (next == null) main.removeCallbacks(expire);
        if (frameQueued) return;
        frameQueued = true;
        main.post(() -> android.view.Choreographer.getInstance().postFrameCallback(time -> {
            synchronized (ThumbPalette.this) { frameQueued = false; }
            render();
        }));
    }

    private void clearWindow() {
        if (view == null) return;
        try { window.removeViewImmediate(view); }
        catch (IllegalArgumentException ignored) {}
        view = null;
        renderedSetup = null;
        cards = null;
        renderedLayout = null;
    }

    private void render() {
        Selection current = selection;
        if (current == null) { clearWindow(); return; }
        if (current.setup != renderedSetup || current.side != renderedSide || current.layout != renderedLayout) clearWindow();
        if (view == null) {
            try {
                int type = WindowManager.LayoutParams.TYPE_SYSTEM_ERROR;
                Display display = context.getSystemService(DisplayManager.class).getDisplay(Display.DEFAULT_DISPLAY);
                if (display == null) { cancel(); return; }
                Context overlay = context.createDisplayContext(display).createWindowContext(type,null);
                window = overlay.getSystemService(WindowManager.class);
                FrameLayout panel = new FrameLayout(overlay);
                panel.setImportantForAccessibility(View.IMPORTANT_FOR_ACCESSIBILITY_NO_HIDE_DESCENDANTS);
                cards = new ThumbGlass[current.layout.x.length];
                for (int i = 0; i < cards.length; i++) {
                    Setup config = current.setup;
                    ThumbGlass card = new ThumbGlass(overlay,config.names[current.offset+i]);
                    ThumbFanLayout fan = current.layout;
                    FrameLayout.LayoutParams frame = new FrameLayout.LayoutParams(
                            Math.round(fan.cardWidth),Math.round(fan.cardHeight));
                    frame.leftMargin = Math.round(fan.x[i]-fan.cardWidth/2);
                    frame.topMargin = Math.round(fan.y[i]-fan.cardHeight/2);
                    panel.addView(card,frame);
                    card.reveal(i,(current.x-fan.x[i])*.24f,(current.y-fan.y[i])*.24f);
                    cards[i] = card;
                }
                WindowManager.LayoutParams params = new WindowManager.LayoutParams(-1,-1,type,
                        WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE | WindowManager.LayoutParams.FLAG_NOT_TOUCHABLE
                                | WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN,PixelFormat.TRANSLUCENT);
                params.setFitInsetsTypes(0);
                params.layoutInDisplayCutoutMode = WindowManager.LayoutParams.LAYOUT_IN_DISPLAY_CUTOUT_MODE_ALWAYS;
                params.setTitle("HyperBack thumb shortcuts");
                window.addView(panel,params);
                view = panel;
                renderedSetup = current.setup;
                renderedSide = current.side;
                renderedLayout = current.layout;
                if (!readNativeMaterial) {
                    readNativeMaterial = true;
                    nativeMaterial = ThumbGlass.loadNativeMaterial(overlay);
                }
                for (ThumbGlass card : cards) card.post(() -> {
                    if (card.isAttachedToWindow()) card.enableNativeGlass(nativeMaterial);
                });
            } catch (RuntimeException error) {
                Firmware.log("HyperBack: thumb palette window unavailable · "+error.getClass().getSimpleName());
                cancel();
                return;
            }
        }
        for (int i = 0; i < cards.length; i++) cards[i].highlight(i == current.slot);
    }
}
