package dev.hyperback.gestures;

import android.content.Context;
import android.graphics.Color;
import android.graphics.Typeface;
import android.graphics.drawable.GradientDrawable;
import android.graphics.drawable.LayerDrawable;
import android.text.TextUtils;
import android.view.Gravity;
import android.view.View;
import android.view.ViewOutlineProvider;
import android.view.animation.DecelerateInterpolator;
import android.widget.TextView;

final class ThumbGlass extends TextView {
    private final float density;
    private boolean nativeGlass;
    private boolean highlighted;

    ThumbGlass(Context context,String name) {
        super(context);
        density = getResources().getDisplayMetrics().density;
        setGravity(Gravity.CENTER);
        setTypeface(Typeface.create("sans-serif-medium",Typeface.NORMAL));
        setTextSize(12);
        setMaxLines(2);
        setEllipsize(TextUtils.TruncateAt.END);
        setPadding(dp(7),0,dp(7),0);
        setText(name);
        setOutlineProvider(ViewOutlineProvider.BACKGROUND);
        setClipToOutline(true);
        drawGlass();
    }

    static float[] loadNativeMaterial(Context context) {
        try {
            String pkg = "com.android.systemui";
            var resources = context.getPackageManager().getResourcesForApplication(pkg);
            int id = resources.getIdentifier("notification_glass_params_normal","array",pkg);
            if (id == 0) return null;
            String[] values = resources.getStringArray(id);
            if (values.length != 42) return null;
            float[] params = new float[values.length];
            for (int i = 0; i < values.length; i++) params[i] = Float.parseFloat(values[i]);
            return params;
        } catch (android.content.pm.PackageManager.NameNotFoundException | RuntimeException ignored) {
            return null;
        }
    }

    void enableNativeGlass(float[] params) {
        if (params == null || !isHardwareAccelerated()) return;
        try {
            var background = View.class.getMethod("setMiBackgroundBlurMode",int.class);
            var blurMode = View.class.getMethod("setMiViewBlurMode",int.class);
            var radius = View.class.getMethod("setMiGlassBlurRadius",int.class,int.class);
            var material = View.class.getMethod("setMiViewMaterialType",int.class);
            var glass = View.class.getMethod("setMiGlass",float[].class);
            background.invoke(this,1);
            blurMode.invoke(this,1);
            radius.invoke(this,dp(12),dp(28));
            glass.invoke(this,(Object)params);
            material.invoke(this,1);
            nativeGlass = true;
            drawGlass();
        } catch (ReflectiveOperationException | RuntimeException ignored) {
            // Keep the neutral glass finish on builds without Xiaomi's renderer.
        }
    }

    void highlight(boolean selected) {
        if (highlighted == selected) return;
        highlighted = selected;
        drawGlass();
    }

    void reveal(int order,int direction) {
        reveal(order,-direction*dp(14),dp(8));
    }

    void reveal(int order,float startX,float startY) {
        setAlpha(0);
        setTranslationX(startX);
        setTranslationY(startY);
        setScaleX(.93f);
        setScaleY(.93f);
        animate().alpha(1).translationX(0).translationY(0).scaleX(1).scaleY(1)
                .setStartDelay(order*21L).setDuration(220)
                .setInterpolator(new DecelerateInterpolator(1.7f)).start();
    }

    private void drawGlass() {
        int[] body = highlighted
                ? new int[]{0x82ffffff,0x46ffffff,0x3aeeeeee}
                : new int[]{0x39ffffff,0x12ffffff,0x28ededed};
        if (nativeGlass) body = highlighted
                ? new int[]{0x40ffffff,0x1affffff,0x20ffffff}
                : new int[]{0x18ffffff,Color.TRANSPARENT,0x0effffff};
        GradientDrawable base = shape(GradientDrawable.Orientation.TOP_BOTTOM,body);
        base.setStroke(dp(1),highlighted ? 0xeaffffff : 0x88ffffff);
        GradientDrawable lip = shape(GradientDrawable.Orientation.TL_BR,
                new int[]{0x4cffffff,0x0cffffff,Color.TRANSPARENT,0x24ffffff});
        LayerDrawable layers = new LayerDrawable(new android.graphics.drawable.Drawable[]{base,lip});
        layers.setLayerInset(1,dp(2),dp(2),dp(2),dp(2));
        setBackground(layers);
        setTextColor(Color.WHITE);
        setShadowLayer(dp(3),0,dp(1),0xf0000000);
    }

    private GradientDrawable shape(GradientDrawable.Orientation direction,int[] colors) {
        GradientDrawable drawable = new GradientDrawable(direction,colors);
        drawable.setCornerRadius(dp(22));
        return drawable;
    }

    private int dp(int value) { return Math.round(value*density); }
}
