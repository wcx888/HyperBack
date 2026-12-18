package dev.hyperback.gestures;

import android.content.ComponentName;
import android.content.Context;
import android.content.Intent;
import android.content.pm.ActivityInfo;
import android.content.pm.PackageManager;
import android.net.Uri;

final class ShortcutActions {
    private static final String WECHAT = "com.tencent.mm";
    private static final String ALIPAY = "com.eg.android.AlipayGphone";

    private ShortcutActions() {}

    static boolean accessible(ActivityInfo activity) {
        return activity.exported && activity.enabled && activity.applicationInfo.enabled
                && (activity.permission == null || activity.permission.isEmpty());
    }

    static Uri miniProgram(String value) {
        Uri uri = Uri.parse(value.trim());
        if ("weixin".equals(uri.getScheme()) && "dl".equals(uri.getEncodedAuthority())
                && ("/business/".equals(uri.getPath()) || "/business".equals(uri.getPath()))) {
            String token = uri.getQueryParameter("t");
            if (token != null && !token.isBlank()) return uri;
        }
        if ("https".equals(uri.getScheme()) && "wxaurl.cn".equals(uri.getEncodedAuthority())
                && uri.getPath() != null && uri.getPath().length() > 1) return uri;
        return null;
    }

    static boolean launch(Context context,int action,String target) {
        return launch(context,action,target,false);
    }

    static boolean launch(Context context,int action,String target,boolean freeform) {
        Intent[] routes = switch (action) {
            case Bindings.WECHAT_PAY -> new Intent[] {
                    view("weixin://widget/pay",WECHAT).addCategory(Intent.CATEGORY_BROWSABLE),
                    new Intent(Intent.ACTION_VIEW).setClassName(WECHAT,WECHAT+".plugin.offline.ui.WalletOfflineCoinPurseUI")
                            .putExtra("key_entry_scene",2)
            };
            case Bindings.WECHAT_SCAN -> new Intent[] {
                    new Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_LAUNCHER)
                            .setClassName(WECHAT,WECHAT+".plugin.scanner.ui.BaseScanUI"),
                    new Intent(Intent.ACTION_MAIN).setClassName(WECHAT,WECHAT+".ui.LauncherUI")
                            .putExtra("LauncherUI.From.Scaner.Shortcut",true)
                            .addFlags(Intent.FLAG_ACTIVITY_CLEAR_TOP)
            };
            case Bindings.ALIPAY_PAY -> {
                Intent pay = view("alipays://platformapi/startapp?appId=20000056&chInfo=ch_xiaomiLeft",ALIPAY);
                yield new Intent[] {new Intent(pay).setClassName(ALIPAY,ALIPAY+".FastStartActivity"),pay};
            }
            case Bindings.ALIPAY_SCAN -> new Intent[] {view(
                    "alipays://platformapi/startapp?appId=10000007&sourceId=xiaomiLeft&source=shortcut&showOthers=true&chInfo=ch_xiaomiLeft",ALIPAY)};
            case Bindings.APP -> new Intent[] {context.getPackageManager().getLaunchIntentForPackage(target)};
            case Bindings.APP_PAGE -> {
                ComponentName component = ComponentName.unflattenFromString(target);
                yield new Intent[] {component == null ? null : new Intent().setComponent(component)};
            }
            case Bindings.MINI_PROGRAM -> {
                Uri uri = miniProgram(target);
                yield new Intent[] {uri == null ? null : new Intent(Intent.ACTION_VIEW,uri)
                        .setPackage("weixin".equals(uri.getScheme()) ? WECHAT : null)};
            }
            default -> new Intent[0];
        };
        for (Intent intent : routes) {
            if (intent == null) continue;
            try {
                ComponentName component = intent.getComponent();
                if (component != null) {
                    try {
                        if (!accessible(context.getPackageManager().getActivityInfo(component,0))) continue;
                    } catch (PackageManager.NameNotFoundException hidden) {
                        // For a manually entered page, Android can resolve and check it at launch.
                        if (action != Bindings.APP_PAGE) continue;
                    }
                }
                intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
                if (freeform) {
                    String pkg = component == null ? intent.getPackage() : component.getPackageName();
                    android.app.ActivityOptions options = nativeWindowOptions(context,pkg);
                    if (options == null) return false;
                    context.startActivity(intent,options.toBundle());
                } else context.startActivity(intent);
                return true;
            } catch (android.content.ActivityNotFoundException | SecurityException ignored) {
                // A later route may be supported by this version of the application.
            }
        }
        return false;
    }

    /** Xiaomi ActivityOptions path adapted from MMGG v2.0.3 HyperOsFreeformBridge. */
    private static android.app.ActivityOptions nativeWindowOptions(Context context,String packageName) {
        if (packageName == null || packageName.isBlank()) return null;
        try {
            Class<?> manager = Class.forName("miui.app.MiuiFreeFormManager");
            Object result = Firmware.call(manager,"getActivityOptions",
                    new Class<?>[]{Context.class,String.class,boolean.class,boolean.class},
                    context,packageName,true,false);
            return result instanceof android.app.ActivityOptions options ? options : null;
        } catch (ReflectiveOperationException | RuntimeException | LinkageError unavailable) {
            return null;
        }
    }

    private static Intent view(String link,String pkg) {
        return new Intent(Intent.ACTION_VIEW,Uri.parse(link)).setPackage(pkg);
    }
}
