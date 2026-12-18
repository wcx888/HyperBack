package dev.hyperback.gestures;

/** Single-row fan adapted from MMGG v2.0.3 GestureGeometry (GPL-3.0-only). */
final class ThumbFanLayout {
    final float[] x, y;
    final float cardWidth, cardHeight;

    ThumbFanLayout(int side,float width,float height,float density,int count) {
        cardWidth = Math.min(82*density,width*.29f);
        cardHeight = 46*density;
        float radius = Math.min(186*density,width-cardWidth-14*density);
        x = new float[count];
        y = new float[count];
        for (int i = 0; i < count; i++) {
            // One ascending arc, starting at the slot nearest the bottom.
            double angle = Math.toRadians(count == 1 ? 47 : 12+70.0*i/(count-1));
            float inward = (float)(radius*Math.cos(angle));
            float up = (float)(radius*Math.sin(angle));
            float leftCenter = Math.max(cardWidth*.5f+7*density,inward);
            x[i] = side > 0 ? leftCenter : width-leftCenter;
            y[i] = height-Math.max(cardHeight*.5f+7*density,up);
        }
    }

    ThumbFanLayout(float width,float height,float density,int side,int count) {
        cardWidth = Math.min(72*density,width*.21f);
        cardHeight = cardWidth;
        x = new float[count];
        y = new float[count];
        var points = HoneycombSlotLayout.compactPoints(count,cardWidth+7*density);
        float centerX = width*(side > 0 ? .43f : .57f);
        float centerY = Math.max(cardHeight*2,height-278*density);
        for (int i=0;i<count;i++) {
            x[i] = centerX+points.get(i).x;
            y[i] = centerY+points.get(i).y;
        }
    }

    int selection(float touchX,float touchY) {
        int selected = -1;
        float nearest = 1f;
        for (int i = 0; i < x.length; i++) {
            float dx = (touchX-x[i])/(cardWidth*.5f);
            float dy = (touchY-y[i])/(cardHeight*.5f);
            float distance = dx*dx+dy*dy;
            if (distance < nearest) {
                nearest = distance;
                selected = i;
            }
        }
        return selected;
    }
}
