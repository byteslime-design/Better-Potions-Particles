package com.slimebyte.potions;

/** Colour maths for liquids: one potion colour becomes a lit surface, a bright rim and a rich, darker bottom. */
public final class Shades {

    private Shades() {}

    public static int mix(int a, int b, float t) {
        t = Math.max(0, Math.min(1, t));
        int r = Math.round((a >> 16 & 255) + ((b >> 16 & 255) - (a >> 16 & 255)) * t);
        int g = Math.round((a >> 8 & 255) + ((b >> 8 & 255) - (a >> 8 & 255)) * t);
        int l = Math.round((a & 255) + ((b & 255) - (a & 255)) * t);
        return r << 16 | g << 8 | l;
    }

    /** Darker, and a touch more saturated, the way deep liquid looks. */
    public static int deep(int c, float k) {
        float r = c >> 16 & 255, g = c >> 8 & 255, b = c & 255, m = (r + g + b) / 3;
        r = Math.max(0, m + (r - m) * 1.25f) * k;
        g = Math.max(0, m + (g - m) * 1.25f) * k;
        b = Math.max(0, m + (b - m) * 1.20f) * k + 10 * (1 - k);
        return Math.min(255, (int) r) << 16 | Math.min(255, (int) g) << 8 | Math.min(255, (int) b);
    }

    /** depth 0 at the surface, 1 at the lowest point. */
    public static int liquid(int c, float depth, boolean surface) {
        if (surface) return mix(c, 0xFFFFFF, 0.42f);
        if (depth < 0.12f) return mix(mix(c, 0xFFFFFF, 0.30f), c, depth / 0.12f);
        return mix(c, deep(c, 0.52f), (depth - 0.12f) / 0.88f);
    }
}
