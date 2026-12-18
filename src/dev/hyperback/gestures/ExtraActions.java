package dev.hyperback.gestures;

import android.content.Context;
import android.content.Intent;
import android.hardware.camera2.CameraCharacteristics;
import android.hardware.camera2.CameraManager;
import android.os.Handler;
import android.os.Build;
import android.provider.Settings;

final class ExtraActions {
    private final Context context;
    private final Handler worker;
    private String torchId;
    private volatile Boolean torchOn;
    ExtraActions(Context context, Handler worker) {
        this.context = context;
        this.worker = worker;
    }

    private CameraManager.TorchCallback callback;
    void monitorTorch(boolean needed) {
        if (needed == (callback != null)) return;
        try {
            CameraManager manager = context.getSystemService(CameraManager.class);
            if (!needed) {
                manager.unregisterTorchCallback(callback);
                callback = null;
                torchId = null;
                torchOn = null;
                return;
            }
            for (String id : manager.getCameraIdList()) {
                CameraCharacteristics c = manager.getCameraCharacteristics(id);
                if (Integer.valueOf(CameraCharacteristics.LENS_FACING_BACK).equals(c.get(CameraCharacteristics.LENS_FACING)) &&
                        Boolean.TRUE.equals(c.get(CameraCharacteristics.FLASH_INFO_AVAILABLE))) {
                    torchId = id;
                    break;
                }
            }
            if (torchId == null) return;
            var listener = new CameraManager.TorchCallback() {
                @Override public void onTorchModeChanged(String id, boolean on) {
                    if (this == callback && id.equals(torchId)) torchOn = on;
                }
                @Override public void onTorchModeUnavailable(String id) {
                    if (this == callback && id.equals(torchId)) torchOn = null;
                }
            };
            manager.registerTorchCallback(listener,worker);
            callback = listener;
        } catch (Exception e) { android.util.Log.w("HyperBack", "Torch unavailable", e); }
    }

    void torch() throws Exception {
        Boolean enabled = torchOn;
        if (torchId == null || enabled == null) return;
        if ("Xiaomi".equalsIgnoreCase(Build.MANUFACTURER)
                && Settings.Global.getString(context.getContentResolver(),"torch_state") != null) {
            // Use the same user-facing controller as the power-key flashlight shortcut.
            context.sendBroadcast(new Intent("miui.intent.action.TOGGLE_TORCH")
                    .setPackage("com.android.systemui")
                    .addFlags(Intent.FLAG_RECEIVER_FOREGROUND)
                    .putExtra("miui.intent.extra.IS_ENABLE",!enabled));
        } else {
            context.getSystemService(CameraManager.class).setTorchMode(torchId,!enabled);
        }
    }

}
