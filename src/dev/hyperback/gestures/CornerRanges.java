package dev.hyperback.gestures;

final class CornerRanges {
    static final String ENABLED = "native_corner_cut";
    static final String BACK = "native_back_cut_height", BOTTOM = "native_home_cut_width";
    static final int MIN = 0, MAX = 160, DEFAULT = 72;
    private static final int DEFAULT_PALETTE_ZONE = 56;

    static int clamp(int dp) { return Math.max(MIN, Math.min(MAX,dp)); }

    static int backMargin(int height,int cut) { return Math.min(cut,height/4); }

    static int bottomMargin(int width,int cut) { return Math.min(cut,Math.round(width*.45f)); }

    static boolean blocksBack(float y,float height,float cut) {
        return cut > 0 && y >= height-Math.min(cut,height*.25f) && y < height;
    }

    static boolean blocksBottom(float x,float width,float cut) {
        float margin = Math.min(cut,width*.45f);
        return margin > 0 && (x < margin || x >= width-margin);
    }

    static int paletteSide(float x,float y,float width,float height,float density,int back,int bottom) {
        float sideExtent = Math.min((bottom > 0 ? bottom : DEFAULT_PALETTE_ZONE)*density,width*.45f);
        float bottomExtent = Math.min((back > 0 ? back : DEFAULT_PALETTE_ZONE)*density,height*.25f);
        if (x < 0 || x >= width || y < height-bottomExtent || y >= height) return 0;
        if (x < sideExtent) return 1;
        return x >= width-sideExtent ? -1 : 0;
    }

    private CornerRanges() {}
}
