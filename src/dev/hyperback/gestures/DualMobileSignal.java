package dev.hyperback.gestures;

import android.content.Context;
import android.content.pm.PackageManager.NameNotFoundException;
import android.content.res.Resources;
import android.database.ContentObserver;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.Paint;
import android.graphics.Rect;
import android.graphics.Typeface;
import android.graphics.drawable.Drawable;
import android.os.Handler;
import android.os.Looper;
import android.telephony.SubscriptionInfo;
import android.telephony.SubscriptionManager;
import android.telephony.TelephonyCallback;
import android.telephony.TelephonyDisplayInfo;
import android.telephony.TelephonyManager;
import android.util.SparseArray;
import android.view.View;
import android.view.ViewGroup;
import android.widget.LinearLayout;

import java.lang.ref.WeakReference;
import java.lang.reflect.Method;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.WeakHashMap;

/** HyperCeiler signal vectors, with the active data subscription shown on the upper row. */
final class DualMobileSignal {
    static final String ENABLED = "dual_mobile_signal";
    private static final String STATUS = "com.android.systemui.statusbar.";
    private static final String UI = STATUS + "pipeline.mobile.ui.";
    private static final int[][] SIGNAL_ICONS = {
            {R.drawable.statusbar_signal_1_0_tint, R.drawable.statusbar_signal_1_1_tint,
                    R.drawable.statusbar_signal_1_2_tint, R.drawable.statusbar_signal_1_3_tint,
                    R.drawable.statusbar_signal_1_4_tint, R.drawable.statusbar_signal_1_5_tint},
            {R.drawable.statusbar_signal_2_0_tint, R.drawable.statusbar_signal_2_1_tint,
                    R.drawable.statusbar_signal_2_2_tint, R.drawable.statusbar_signal_2_3_tint,
                    R.drawable.statusbar_signal_2_4_tint, R.drawable.statusbar_signal_2_5_tint}
    };
    private record Signal(int subId, int slot, int bars, String type) {}

    private final Handler main = new Handler(Looper.getMainLooper());
    private final WeakHashMap<ViewGroup, Integer> views = new WeakHashMap<>();
    private final WeakHashMap<ViewGroup, Integer> colors = new WeakHashMap<>();
    private final WeakHashMap<Object, WeakReference<ViewGroup>> bindings = new WeakHashMap<>();
    private final int rowsId = View.generateViewId();
    private final Runnable redraw = this::refresh;
    private volatile Object network;
    private boolean warned;
    private boolean observing;
    private volatile boolean enabled;
    private boolean configDirty = true;
    private TelephonyManager telephony;
    private boolean listeningForData;
    private Resources moduleResources;
    private final DataSubscriptionListener dataListener = new DataSubscriptionListener();

    private final class DataSubscriptionListener extends TelephonyCallback
            implements TelephonyCallback.ActiveDataSubscriptionIdListener {
        @Override public void onActiveDataSubscriptionIdChanged(int subId) {
            if (enabled) schedule();
        }
    }

    static void install(Module module, ClassLoader loader) {
        try {
            new DualMobileSignal().hook(module, loader);
        } catch (RuntimeException | LinkageError error) {
            Firmware.log("Dual mobile signal unavailable: " + error);
        }
    }

    private void hook(Module module, ClassLoader loader) {
        Class<?> mobile = Firmware.type(STATUS + "connectivity.MobileSignalController", loader);
        Class<?> callback = Firmware.type(STATUS + "connectivity.SignalCallback", loader);
        Class<?> networkClass = Firmware.type(STATUS + "connectivity.NetworkControllerImpl", loader);
        Class<?> view = Firmware.type(UI + "view.ModernStatusBarMobileView", loader);
        Class<?> binder = Firmware.type(UI + "binder.MiuiMobileIconBinder", loader);
        Method signalUpdate = Firmware.method(mobile, "notifyListeners", callback);
        Method subscriptions = Firmware.method(networkClass, "setCurrentSubscriptionsLocked", List.class);
        Method bind = Firmware.method(binder, "bind", ViewGroup.class,
                Firmware.type(UI + "viewmodel.LocationBasedMobileViewModel", loader),
                Firmware.type(UI + "viewmodel.MiuiMobileIconViewModel", loader),
                Firmware.type(UI + "MobileViewLogger", loader));
        Method dark = Firmware.method(bind.getReturnType(), "onDarkChanged",
                int.class, boolean.class, boolean.class);
        Method tint = Firmware.method(bind.getReturnType(), "onIconTintChanged", int.class, int.class);

        module.hook(signalUpdate).intercept(chain -> {
            Object result = chain.proceed();
            if (!enabled && network != null) return result;
            try {
                networkChanged(Firmware.field(chain.getThisObject(), "mNetworkController"));
            } catch (RuntimeException error) { warn(error); }
            return result;
        });
        module.hook(subscriptions).intercept(chain -> {
            Object result = chain.proceed();
            networkChanged(chain.getThisObject());
            return result;
        });
        module.hook(bind).intercept(chain -> {
            Object result = chain.proceed();
            if (chain.getArg(0) instanceof ViewGroup root && view.isInstance(root)) {
                try {
                    views.put(root, (Integer) Firmware.call(root, "getSubId"));
                    bindings.put(result, new WeakReference<>(root));
                    if (!observing) {
                        root.getContext().getContentResolver().registerContentObserver(Config.topic("signal"),false,
                                new ContentObserver(main) {
                                    @Override public void onChange(boolean selfChange) {
                                        configDirty = true;
                                        schedule();
                                    }
                                });
                        observing = true;
                    }
                    schedule();
                } catch (RuntimeException error) { warn(error); }
            }
            return result;
        });
        for (Method method : List.of(dark, tint)) {
            module.hook(method).intercept(chain -> {
                Object result = chain.proceed();
                WeakReference<ViewGroup> reference = bindings.get(chain.getThisObject());
                ViewGroup root = reference == null ? null : reference.get();
                if (root != null) {
                    int color = (Integer) chain.getArg(0);
                    colors.put(root, color);
                    Rows rows = root.findViewById(rowsId);
                    if (rows != null) {
                        rows.setColor(color);
                    }
                }
                return result;
            });
        }
    }

    private void networkChanged(Object controller) {
        boolean first = network == null;
        network = controller;
        if (enabled || first) schedule();
    }

    private void schedule() {
        main.removeCallbacks(redraw);
        main.post(redraw);
    }

    private void refresh() {
        if (views.isEmpty()) return;
        try {
            Context context = views.keySet().iterator().next().getContext();
            if (configDirty) {
                var config = context.getContentResolver().call(Config.URI, ENABLED, null, null);
                enabled = config != null && config.getBoolean(ENABLED);
                configDirty = config == null;
            }
            updateDataListener(context);
            if (!enabled) {
                views.forEach((root, subId) -> apply(root, List.of(), false, ""));
                return;
            }
            Object controller = network;
            List<Signal> signals = controller == null ? List.of() : signals(controller);
            int dataSubId = SubscriptionManager.getActiveDataSubscriptionId();
            if (!SubscriptionManager.isValidSubscriptionId(dataSubId)) {
                dataSubId = SubscriptionManager.getDefaultDataSubscriptionId();
            }
            String dataType = dataType(signals, dataSubId);
            if (signals.size() == 2 && signals.get(1).subId == dataSubId) {
                signals = List.of(signals.get(1), signals.get(0));
            }
            List<Signal> ordered = signals;
            // Keep the same native host across data SIM changes.
            int hostSubId = ordered.size() == 2
                    ? (ordered.get(0).slot < ordered.get(1).slot ? ordered.get(0).subId : ordered.get(1).subId) : -1;
            views.forEach((root, subId) -> {
                boolean paired = ordered.size() == 2
                        && (subId == ordered.get(0).subId || subId == ordered.get(1).subId);
                apply(root, paired ? ordered : List.of(), subId == hostSubId, dataType);
            });
        } catch (RuntimeException error) { warn(error); }
    }

    private void updateDataListener(Context context) {
        if (enabled == listeningForData) return;
        if (telephony == null) telephony = context.getSystemService(TelephonyManager.class);
        if (telephony == null) return;
        try {
            if (enabled) telephony.registerTelephonyCallback(context.getMainExecutor(), dataListener);
            else telephony.unregisterTelephonyCallback(dataListener);
            listeningForData = enabled;
        } catch (RuntimeException error) { warn(error); }
    }

    private static String dataType(List<Signal> signals, int dataSubId) {
        for (Signal signal : signals) {
            if (signal.subId == dataSubId) return signal.type;
        }
        return "";
    }

    private List<Signal> signals(Object networkController) {
        SparseArray<?> controllers = (SparseArray<?>) Firmware.field(networkController, "mMobileSignalControllers");
        if (controllers.size() != 2) return List.of();
        List<Signal> signals = new ArrayList<>(2);
        for (int i = 0; i < controllers.size(); i++) {
            Object controller = controllers.valueAt(i);
            SubscriptionInfo sub = (SubscriptionInfo) Firmware.field(controller, "mSubscriptionInfo");
            Object state = Firmware.field(controller, "mCurrentState");
            if (sub.getSimSlotIndex() < 0 || !Boolean.TRUE.equals(Firmware.field(state, "enabled"))
                    || Boolean.TRUE.equals(Firmware.field(state, "airplaneMode"))) return List.of();
            boolean connected = Boolean.TRUE.equals(Firmware.field(state, "connected"));
            int level = connected ? signalLevel((Integer) Firmware.field(state, "level")) : 0;
            TelephonyDisplayInfo info = (TelephonyDisplayInfo) Firmware.field(state, "telephonyDisplayInfo");
            String type = connected && info != null
                    ? networkType(info.getNetworkType(), info.getOverrideNetworkType()) : "";
            signals.add(new Signal(sub.getSubscriptionId(), sub.getSimSlotIndex(), level, type));
        }
        signals.sort(Comparator.comparingInt(Signal::slot));
        return signals.get(0).slot == signals.get(1).slot ? List.of() : signals;
    }

    static int signalLevel(int bars) {
        return Math.max(0, Math.min(5, bars >= 2 ? bars + 1 : bars));
    }

    static String networkType(int network, int override) {
        if (override == TelephonyDisplayInfo.OVERRIDE_NETWORK_TYPE_NR_NSA
                || override == TelephonyDisplayInfo.OVERRIDE_NETWORK_TYPE_NR_ADVANCED
                || override == 4 || network == TelephonyManager.NETWORK_TYPE_NR) return "5G";
        return switch (network) {
            case TelephonyManager.NETWORK_TYPE_LTE, 19 -> "4G";
            case TelephonyManager.NETWORK_TYPE_UMTS, TelephonyManager.NETWORK_TYPE_EVDO_0,
                    TelephonyManager.NETWORK_TYPE_EVDO_A, TelephonyManager.NETWORK_TYPE_HSDPA,
                    TelephonyManager.NETWORK_TYPE_HSUPA, TelephonyManager.NETWORK_TYPE_HSPA,
                    TelephonyManager.NETWORK_TYPE_EVDO_B, TelephonyManager.NETWORK_TYPE_EHRPD,
                    TelephonyManager.NETWORK_TYPE_HSPAP, TelephonyManager.NETWORK_TYPE_TD_SCDMA -> "3G";
            case TelephonyManager.NETWORK_TYPE_GPRS, TelephonyManager.NETWORK_TYPE_EDGE,
                    TelephonyManager.NETWORK_TYPE_CDMA, TelephonyManager.NETWORK_TYPE_1xRTT,
                    TelephonyManager.NETWORK_TYPE_IDEN, TelephonyManager.NETWORK_TYPE_GSM -> "2G";
            default -> "";
        };
    }

    private void apply(ViewGroup root, List<Signal> signals, boolean primary, String dataType) {
        Rows rows = root.findViewById(rowsId);
        if (signals.isEmpty()) {
            if (rows != null) rows.restore();
            return;
        }
        if (rows == null) {
            View groupView = named(root, "mobile_group");
            if (!(groupView instanceof LinearLayout group)) return;
            View signal = named(root, "mobile_signal_container");
            View type = named(root, "mobile_type_single");
            if (signal == null || signal.getParent() != group) return;
            if (moduleResources == null) {
                try {
                    moduleResources = root.getContext()
                            .createPackageContext("dev.hyperback.gestures", 0).getResources();
                } catch (NameNotFoundException error) {
                    warn(new IllegalStateException("Module resources unavailable", error));
                    return;
                }
            }
            rows = new Rows(root, group, primary ? signal : group, primary ? type : null,
                    moduleResources);
            rows.setId(rowsId);
            rows.setColor(colors.getOrDefault(root, Color.WHITE));
            if (primary) group.addView(rows, group.indexOfChild(signal),
                    new LinearLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT,
                            ViewGroup.LayoutParams.MATCH_PARENT));
            else group.addView(rows, new LinearLayout.LayoutParams(0, 0));
            rows.collapseNative();
        }
        rows.setSignals(signals, dataType);
    }

    private static View named(View root, String name) {
        int id = root.getResources().getIdentifier(name, "id", "com.android.systemui");
        return id == 0 ? null : root.findViewById(id);
    }

    private void warn(RuntimeException error) {
        if (!warned) {
            warned = true;
            Firmware.log("Dual mobile signal: " + error);
        }
    }

    private static final class Rows extends View {
        final ViewGroup root;
        final LinearLayout parent;
        final View nativeSignal, nativeType;
        final int nativeWidth, typeWidth;
        final boolean rootClips, parentClips;
        final Paint badgePaint = new Paint(Paint.ANTI_ALIAS_FLAG);
        final Rect badgeBounds = new Rect();
        final Resources resources;
        final Drawable[] icons = new Drawable[SIGNAL_ICONS.length];
        List<Signal> signals = List.of();
        String dataType = "";
        int color = Color.WHITE;
        int badgeWidth;

        Rows(ViewGroup root, LinearLayout parent, View nativeSignal, View nativeType, Resources resources) {
            super(parent.getContext());
            this.root = root;
            this.parent = parent;
            this.nativeSignal = nativeSignal;
            this.nativeType = nativeType;
            this.resources = resources;
            nativeWidth = nativeSignal.getLayoutParams().width;
            typeWidth = nativeType == null ? 0 : nativeType.getLayoutParams().width;
            rootClips = root.getClipChildren();
            parentClips = parent.getClipChildren();
            badgePaint.setTypeface(Typeface.create("mipro-bold", Typeface.NORMAL));
            try {
                Class<?> drawable = Firmware.type("com.miui.systemui.statusbar.views.MobileTypeDrawable",
                        root.getClass().getClassLoader());
                Firmware.call(drawable, "setMiuiStatusBarTypeface", new Class<?>[]{Paint[].class},
                        (Object) new Paint[]{badgePaint});
            } catch (RuntimeException | LinkageError ignored) {}
            int font = root.getResources().getIdentifier("statusbar_signal_size", "dimen", "com.android.systemui");
            badgePaint.setTextSize(font == 0 ? dp(8) : root.getResources().getDimensionPixelSize(font));
            setImportantForAccessibility(nativeSignal == parent ? IMPORTANT_FOR_ACCESSIBILITY_NO
                    : IMPORTANT_FOR_ACCESSIBILITY_YES);
        }

        void collapseNative() {
            if (nativeSignal == parent) root.setClipChildren(true);
            else parent.setClipChildren(true);
            resize(nativeSignal, 0);
            if (nativeType != null) resize(nativeType, 0);
        }

        void restore() {
            if (nativeSignal == parent) root.setClipChildren(rootClips);
            else parent.setClipChildren(parentClips);
            resize(nativeSignal, nativeWidth);
            if (nativeType != null) resize(nativeType, typeWidth);
            parent.removeView(this);
        }

        private static void resize(View view, int width) {
            ViewGroup.LayoutParams layout = view.getLayoutParams();
            if (layout.width != width) {
                layout.width = width;
                view.setLayoutParams(layout);
            }
        }

        void setSignals(List<Signal> next, String nextType) {
            if (signals.equals(next) && dataType.equals(nextType)) return;
            if (nativeSignal == parent) return;
            for (int row = 0; row < icons.length; row++) {
                int level = next.get(row).bars;
                if (signals.isEmpty() || signals.get(row).bars != level) {
                    icons[row] = resources.getDrawable(SIGNAL_ICONS[row][level], null).mutate();
                    icons[row].setTint(color);
                }
            }
            signals = next;
            if (!dataType.equals(nextType)) {
                dataType = nextType;
                badgeWidth = (int) Math.ceil(badgePaint.measureText(dataType));
                badgePaint.getTextBounds(dataType, 0, dataType.length(), badgeBounds);
                requestLayout();
            }
            setContentDescription("双卡信号" + (dataType.isEmpty() ? "" : "，移动网络 " + dataType));
            invalidate();
        }

        void setColor(int value) {
            color = value;
            badgePaint.setColor(value);
            for (Drawable icon : icons) if (icon != null) icon.setTint(value);
            invalidate();
        }

        private int dp(float value) { return Math.round(value * getResources().getDisplayMetrics().density); }
        private int iconWidth() { return Math.round(dp(20) * (60f / 56f)); }
        private int iconStart() { return Math.max(0, badgeWidth - dp(6)); }

        @Override protected void onMeasure(int width, int height) {
            // Preserve trailing whitespace lost when the native mobile drawable collapses.
            // The two 3x reference captures differ by 7–8 physical pixels at the Wi-Fi edge.
            setMeasuredDimension(resolveSize(iconStart() + iconWidth() + dp(2.5f), width),
                    resolveSize(dp(20), height));
        }

        @Override protected void onDraw(Canvas canvas) {
            if (signals.size() != 2 || getWidth() == 0) return;
            int top = (getHeight() - dp(20)) / 2;
            int left = iconStart();
            for (Drawable icon : icons) {
                icon.setBounds(left, top, left + iconWidth(), top + dp(20));
                icon.draw(canvas);
            }
            if (!dataType.isEmpty()) {
                // HyperCeiler anchors the native type's vertical midpoint 3 dp below the signal top.
                float baseline = top + dp(3) - (badgeBounds.top + badgeBounds.bottom) / 2f;
                canvas.drawText(dataType, 0, baseline, badgePaint);
            }
        }
    }
}
