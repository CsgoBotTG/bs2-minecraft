package dev.bs2mc.data;

/** Small picture helpers that need no Minecraft classes (so the server and JUnit can use them). */
public final class Pictures {
    private Pictures() {}

    /** {width, height} of a PNG from its header, or null when the bytes are not a PNG. */
    public static int[] pngSize(byte[] png) {
        if (png == null || png.length < 24 || (png[0] & 0xFF) != 0x89 || png[1] != 'P' || png[2] != 'N' || png[3] != 'G')
            return null;
        return new int[] {be32(png, 16), be32(png, 20)};
    }

    private static int be32(byte[] b, int at) {
        return (b[at] & 0xFF) << 24 | (b[at + 1] & 0xFF) << 16 | (b[at + 2] & 0xFF) << 8 | (b[at + 3] & 0xFF);
    }

    /**
     * RPG Maker's hue change of one ARGB pixel (an enemy's battler_hue recolours its picture),
     * the same arithmetic as the VR mod's rotateHue (app/src/assets.js). Grey pixels stay as they are.
     */
    public static int rotateHue(int argb, int degrees) {
        int offset = ((degrees % 360) + 360) % 360;
        int r = argb >> 16 & 0xFF, g = argb >> 8 & 0xFF, b = argb & 0xFF;
        int cmin = Math.min(r, Math.min(g, b)), cmax = Math.max(r, Math.max(g, b));
        double l = (cmin + cmax) / 2.0, c = cmax - cmin;
        if (offset == 0 || c <= 0) return argb;
        double h;
        if (r == cmax) h = 60 * ((((double) (g - b)) / c + 6) % 6);
        else if (g == cmax) h = 60 * (((double) (b - r)) / c + 2);
        else h = 60 * (((double) (r - g)) / c + 4);
        h = (h + offset) % 360;
        double x = c * (1 - Math.abs((h / 60) % 2 - 1));
        double m = l - c / 2, cm = c + m, xm = x + m;
        double[] rgb;
        if (h < 60) rgb = new double[] {cm, xm, m};
        else if (h < 120) rgb = new double[] {xm, cm, m};
        else if (h < 180) rgb = new double[] {m, cm, xm};
        else if (h < 240) rgb = new double[] {m, xm, cm};
        else if (h < 300) rgb = new double[] {xm, m, cm};
        else rgb = new double[] {cm, m, xm};
        return argb & 0xFF000000 | channel(rgb[0]) << 16 | channel(rgb[1]) << 8 | channel(rgb[2]);
    }

    /** Like a canvas (Uint8ClampedArray): round half to even, clamp to 0..255. */
    private static int channel(double v) {
        return (int) Math.max(0, Math.min(255, Math.rint(v)));
    }
}
