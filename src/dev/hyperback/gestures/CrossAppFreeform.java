package dev.hyperback.gestures;

import android.app.ActivityOptions;
import android.content.ComponentName;
import android.content.Context;
import android.content.Intent;
import android.graphics.Rect;
import android.os.Build;
import android.os.Bundle;
import android.util.Log;
import com.leaf.hyperdragshare.gestures.xposed.CenteredFreeformOptions;
import java.lang.reflect.Field;
import java.lang.reflect.Method;
import java.util.Collection;
import java.util.Set;
import java.util.function.BooleanSupplier;

final class CrossAppFreeform {
    static final String ENABLED = "cross_app_freeform";
    private static final String TAG = "CrossAppFreeform";
    private static final String WM = "com.android.server.wm.";
    private static final int WINDOWING_MODE_UNDEFINED = 0;
    private static final int WINDOWING_MODE_FULLSCREEN = 1;
    private static final int WINDOWING_MODE_FREEFORM = 5;
    private static final int ACTIVITY_TYPE_STANDARD = 1;
    private static final String ALIPAY = "com.eg.android.AlipayGphone";
    private static final String ALIPAY_SHORTCUT =
            "com.alipay.android.phone.wallet.shortcuts.bridge.ShortcutsLauncherActivity";
    private static final String ALIPAY_SCHEME = "com.alipay.mobile.quinox.SchemeLauncherActivity";
    private static final String WECHAT = "com.tencent.mm";
    private static final String WECHAT_SHORTCUT = "com.tencent.mm.ui.ShortCutDispatchActivity";
    private static final String WECHAT_SCANNER = "com.tencent.mm.plugin.scanner.ui.BaseScanUI";
    private static final Set<String> SYSTEM_SURFACES = Set.of(
        "android", "com.android.systemui", "com.miui.home", "com.android.settings",
        "com.miui.securitycenter", "com.miui.securitycore", "com.lbe.security.miui",
        "com.android.intentresolver", "com.android.permissioncontroller",
        "com.google.android.permissioncontroller", "com.android.packageinstaller",
        "com.google.android.packageinstaller", "dev.hyperback.gestures"
    );

    static void install(Module module, ClassLoader loader, BooleanSupplier enabled, BooleanSupplier centerNative) {
        if (!"popsicle".equals(Build.DEVICE)) return;
        try {
            installLaunchHook(module, loader, enabled, centerNative);
            Log.i(TAG, "Native launch hook installed");
        } catch (ReflectiveOperationException | RuntimeException | LinkageError error) {
            Log.w(TAG, "Native launch hook unavailable", error);
        }
    }

    private static void installLaunchHook(Module module, ClassLoader loader, BooleanSupplier enabled,
                                          BooleanSupplier centerNative) throws ReflectiveOperationException {
        Class<?> service = Class.forName(WM + "MiuiFreeformServiceImpl", false, loader);
        Class<?> root = Class.forName(WM + "RootWindowContainer", false, loader);
        Class<?> activity = Class.forName(WM + "ActivityRecord", false, loader);
        Class<?> task = Class.forName(WM + "Task", false, loader);
        Class<?> atm = Class.forName(WM + "ActivityTaskManagerService", false, loader);
        Class<?> caller = Class.forName("android.app.IApplicationThread", false, loader);
        Class<?> utils = Class.forName("android.util.MiuiMultiWindowUtils", false, loader);
        Class<?> adapter = Class.forName("android.util.MiuiMultiWindowAdapter", false, loader);

        Method launch = Firmware.method(service, "addLaunchFreeformActivityOptionIfNeed",
            root, String.class, ActivityOptions.class, Intent.class, activity, task, caller, int.class);
        Method applyNative = Firmware.method(service, "modifyOptionsByFreeFormOptions",
            ActivityOptions.class, ActivityOptions.class);
        Method nativeOptions = Firmware.method(utils, "getActivityOptions", Context.class, String.class, boolean.class);
        Method support = Firmware.method(utils, "supportFreeform");
        Method fromBundle = Firmware.method(ActivityOptions.class, "fromBundle", Bundle.class);
        Method getMode = Firmware.method(ActivityOptions.class, "getLaunchWindowingMode");
        Method getDisplay = Firmware.method(ActivityOptions.class, "getLaunchDisplayId");
        Method getTaskId = Firmware.method(ActivityOptions.class, "getLaunchTaskId");
        Method getRoot = Firmware.method(ActivityOptions.class, "getLaunchRootTask");
        Method sourceTask = Firmware.method(activity, "getTask");
        Method visible = Firmware.method(activity, "isVisibleRequested");
        Method activityType = Firmware.method(activity, "getActivityType");
        Method displayId = Firmware.method(activity, "getDisplayId");
        Method targetMode = Firmware.method(task, "getWindowingMode");
        Method taskBounds = Firmware.method(task, "getBounds");
        Field sourcePackage = field(activity, "packageName");
        Field sourceComponent = field(activity, "mActivityComponent");
        Field rootService = field(root, "mService");
        Field systemContext = field(atm, "mContext");
        Field exclusions = field(adapter, "START_FROM_FREEFORM_BLACK_LIST_ACTIVITY");

        module.hook(launch).intercept(chain -> {
            ActivityOptions original = (ActivityOptions) chain.proceed();
            try {
                String callingPackage = (String) chain.getArg(1);
                Intent intent = (Intent) chain.getArg(3);
                Object source = chain.getArg(4);
                Object targetTask = chain.getArg(5);
                ComponentName component = intent == null ? null : intent.getComponent();
                if (source == null || callingPackage == null || component == null) return original;
                String destination = component.getPackageName();
                if (centerNative.getAsBoolean() && original != null && callingPackage.equals(destination)
                        && sourceComponent.get(source) instanceof ComponentName entry
                        && isScannerHandoff(entry, component)
                        && (Integer) getMode.invoke(original) == WINDOWING_MODE_FREEFORM) {
                    Object shortcutTask = sourceTask.invoke(source);
                    if (shortcutTask != null
                            && (Integer) targetMode.invoke(shortcutTask) == WINDOWING_MODE_FREEFORM
                            && taskBounds.invoke(shortcutTask) instanceof Rect bounds && !bounds.isEmpty()) {
                        // The transparent shortcut proxy is part of this launch, not another window to avoid.
                        original.setLaunchBounds(new Rect(bounds));
                        Log.i(TAG, "Scanner inherited native shortcut bounds " + destination + " " + bounds);
                    }
                    return original;
                }
                if (!enabled.getAsBoolean()) return original;
                if (callingPackage.equals(destination) || SYSTEM_SURFACES.contains(callingPackage)
                        || SYSTEM_SURFACES.contains(destination)
                        || !callingPackage.equals(sourcePackage.get(source))
                        || Intent.ACTION_MAIN.equals(intent.getAction())
                        || !(Boolean) visible.invoke(source)
                        || (Integer) activityType.invoke(source) != ACTIVITY_TYPE_STANDARD
                        || (Integer) displayId.invoke(source) != 0) return original;
                Object originatingTask = sourceTask.invoke(source);
                // HyperOS already decides how a launch from a freeform task is hosted.
                if (originatingTask == null || (Integer) targetMode.invoke(originatingTask) == WINDOWING_MODE_FREEFORM) {
                    return original;
                }
                if (targetTask != null && (targetTask == originatingTask
                        || (Integer) targetMode.invoke(targetTask) != WINDOWING_MODE_FULLSCREEN)) {
                    return original;
                }
                if (original != null && ((Integer) getMode.invoke(original) != WINDOWING_MODE_UNDEFINED
                        || (Integer) getDisplay.invoke(original) > 0
                        || (Integer) getTaskId.invoke(original) >= 0
                        || getRoot.invoke(original) != null || original.getLaunchBounds() != null)) {
                    return original;
                }
                Collection<?> blacklist = (Collection<?>) exclusions.get(null);
                if (blacklist.contains(component.flattenToShortString()) || !(Boolean) support.invoke(null)) {
                    return original;
                }
                Context context = (Context) systemContext.get(rootService.get(chain.getArg(0)));
                ActivityOptions defaults = (ActivityOptions) nativeOptions.invoke(null, context, destination, true);
                if (centerNative.getAsBoolean()) {
                    defaults = CenteredFreeformOptions.place(context, destination, defaults, loader);
                }
                Rect bounds = defaults == null ? null : defaults.getLaunchBounds();
                if (bounds == null || bounds.isEmpty()) return original;

                ActivityOptions adjusted = original == null
                    ? ActivityOptions.makeBasic() : (ActivityOptions) fromBundle.invoke(null, original.toBundle());
                if (adjusted == null) return original;
                applyNative.invoke(null, adjusted, defaults);
                return (Integer) getMode.invoke(adjusted) == WINDOWING_MODE_FREEFORM ? adjusted : original;
            } catch (ReflectiveOperationException | RuntimeException | LinkageError error) {
                Log.w(TAG, "Launch left to HyperOS", error);
                return original;
            }
        });
    }

    private static boolean isScannerHandoff(ComponentName source, ComponentName target) {
        if (!source.getPackageName().equals(target.getPackageName())) return false;
        return switch (target.getPackageName()) {
            case ALIPAY -> ALIPAY_SHORTCUT.equals(source.getClassName())
                    && ALIPAY_SCHEME.equals(target.getClassName());
            case WECHAT -> WECHAT_SHORTCUT.equals(source.getClassName())
                    && WECHAT_SCANNER.equals(target.getClassName());
            default -> false;
        };
    }

    private static Field field(Class<?> type, String name) throws NoSuchFieldException {
        Field field = type.getDeclaredField(name);
        field.setAccessible(true);
        return field;
    }
}
