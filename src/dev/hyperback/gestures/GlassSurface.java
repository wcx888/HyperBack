package dev.hyperback.gestures;
import android.graphics.drawable.GradientDrawable;
import android.view.View;
final class GlassSurface extends GradientDrawable {
    GlassSurface(View owner,float radius,boolean backdrop){
        setColor(backdrop?0xfff6f6f8:0xffffffff);
        setCornerRadius(radius);
    }
}
