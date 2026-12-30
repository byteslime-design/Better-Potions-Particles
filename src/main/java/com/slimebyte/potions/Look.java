package com.slimebyte.potions;

/**
 * How every effect looks: its own picture, its own way of moving, and what floats in the bottle.
 * No Minecraft classes in here, so the motion can be drawn and checked outside the game.
 */
public enum Look {
    //                 picture        frames  motion           size   life   in the bottle       glow
    SPEED("streak", 1, Way.WIND, 0.30f, 16, In.RUSH, false),
    SLOWNESS("weight", 1, Way.SINK, 0.11f, 34, In.SETTLE, false),
    HASTE("spark", 2, Way.ZIP, 0.10f, 18, In.RUSH, true),
    MINING_FATIGUE("chip", 1, Way.TUMBLE, 0.10f, 38, In.SETTLE, false),
    STRENGTH("ember", 3, Way.RISE, 0.11f, 26, In.EMBERS, true),
    INSTANT_HEALTH("plus", 1, Way.POP, 0.10f, 22, In.SPARKLE, true),
    INSTANT_DAMAGE("fang", 1, Way.STAB, 0.13f, 20, In.BUBBLES, false),
    JUMP_BOOST("spring", 1, Way.HOP, 0.14f, 24, In.HOP, false),
    NAUSEA("spiral", 4, Way.WOBBLE, 0.17f, 46, In.SWIRL, false),
    REGENERATION("heart", 1, Way.SWAY_UP, 0.12f, 36, In.PULSE, true),
    RESISTANCE("plate", 1, Way.ORBIT, 0.15f, 40, In.SETTLE, false),
    FIRE_RESISTANCE("flame", 4, Way.CIRCLE_UP, 0.13f, 34, In.EMBERS, true),
    WATER_BREATHING("bubble", 4, Way.BUBBLE, 0.11f, 38, In.BUBBLES, false),
    INVISIBILITY("glint", 3, Way.TWINKLE, 0.13f, 22, In.SPARKLE, false),
    BLINDNESS("ink", 4, Way.SMOKE, 0.18f, 40, In.SMOKE, false),
    NIGHT_VISION("star", 3, Way.HALO, 0.11f, 44, In.STARS, true),
    HUNGER("bone", 1, Way.TUMBLE, 0.12f, 34, In.BUBBLES, false),
    WEAKNESS("ash", 2, Way.DRIFT_DOWN, 0.10f, 46, In.SMOKE, false),
    POISON("toxic", 4, Way.BUBBLE, 0.12f, 32, In.FIZZ, false),
    WITHER("petal", 2, Way.DRIFT_DOWN, 0.13f, 48, In.SMOKE, false),
    HEALTH_BOOST("bigheart", 1, Way.BEAT, 0.18f, 34, In.PULSE, true),
    ABSORPTION("goldheart", 1, Way.ORBIT, 0.13f, 40, In.SPARKLE, true),
    SATURATION("wheat", 1, Way.SWAY_UP, 0.14f, 36, In.SETTLE, false),
    GLOWING("mote", 3, Way.TWINKLE, 0.12f, 26, In.STARS, true),
    LEVITATION("shell", 1, Way.CIRCLE_UP, 0.13f, 44, In.LIFT, false),
    LUCK("clover", 1, Way.FLUTTER, 0.14f, 52, In.SPARKLE, false),
    UNLUCK("wilted", 1, Way.FLUTTER, 0.14f, 46, In.SETTLE, false),
    SLOW_FALLING("feather", 1, Way.FEATHER, 0.17f, 64, In.FEATHER, false),
    CONDUIT_POWER("nautilus", 1, Way.ORBIT, 0.13f, 44, In.SWIRL, true),
    DOLPHINS_GRACE("drop", 1, Way.LEAP, 0.12f, 28, In.HOP, false),
    BAD_OMEN("omen", 2, Way.DRIFT_DOWN, 0.13f, 40, In.SMOKE, false),
    HERO_OF_THE_VILLAGE("emerald", 2, Way.POP, 0.12f, 30, In.SPARKLE, true),
    DARKNESS("ink", 4, Way.SMOKE, 0.20f, 46, In.SMOKE, false),
    TRIAL_OMEN("trial", 2, Way.CIRCLE_UP, 0.13f, 38, In.SWIRL, true),
    RAID_OMEN("raid", 2, Way.CIRCLE_UP, 0.13f, 38, In.SWIRL, true),
    WIND_CHARGED("swirl", 4, Way.ORBIT, 0.17f, 26, In.SWIRL, false),
    WEAVING("web", 1, Way.DRIFT_DOWN, 0.15f, 52, In.FEATHER, false),
    OOZING("slime", 1, Way.SINK, 0.12f, 34, In.SETTLE, false),
    INFESTED("bug", 2, Way.SCURRY, 0.12f, 30, In.FIZZ, false),
    /** Anything from another mod: tinted in the effect's own colour. */
    OTHER("orb", 3, Way.SWAY_UP, 0.10f, 32, In.BUBBLES, false),
    WATER("drop", 1, Way.LEAP, 0.10f, 22, In.CALM, false);

    /** How a particle travels. */
    public enum Way { WIND, SINK, ZIP, TUMBLE, RISE, POP, STAB, HOP, WOBBLE, SWAY_UP, ORBIT, CIRCLE_UP, BUBBLE, TWINKLE, SMOKE, HALO,
                      DRIFT_DOWN, BEAT, FLUTTER, FEATHER, LEAP, SCURRY }

    /** What moves inside the bottle. */
    public enum In { CALM, BUBBLES, FIZZ, EMBERS, SPARKLE, STARS, SWIRL, SMOKE, SETTLE, FEATHER, LIFT, PULSE, RUSH, HOP }

    public final String sprite;
    public final int frames, life;
    public final Way way;
    public final float size;
    public final In in;
    public final boolean glow;

    Look(String sprite, int frames, Way way, float size, int life, In in, boolean glow) {
        this.sprite = sprite;
        this.frames = frames;
        this.way = way;
        this.size = size;
        this.life = life;
        this.in = in;
        this.glow = glow;
    }

    /** The look for an effect's name, such as "slow_falling". */
    public static Look of(String effect) {
        for (Look l : values()) if (l != OTHER && l != WATER && l.name().equalsIgnoreCase(effect)) return l;
        return OTHER;
    }

    // ================================================================== motion
    public static final int X = 0, Y = 1, Z = 2, ROLL = 3, SIZE = 4, ALPHA = 5, FRAME = 6, STRETCH = 7;
    private static final float PI = (float) Math.PI, TAU = 2 * PI;

    /** Whether the particle goes along with whoever has the effect. */
    public boolean follows() {
        return switch (way) {
            case ORBIT, HALO, BEAT, CIRCLE_UP, HOP, SCURRY, ZIP -> true;
            default -> false;
        };
    }

    /**
     * Where a particle is, measured from the feet of a body w wide and h tall.
     *
     * @param a  its personal random angle 0..1
     * @param b  a second random number 0..1
     * @param u  how far through its life it is 0..1
     */
    public void at(float a, float b, float u, float w, float h, float[] o) {
        float ang = a * TAU, r = w * (0.62f + 0.30f * b), side = b < 0.5f ? -1 : 1, t = u * life;
        float in = ease(u / 0.14f), out = 1 - ease((u - 0.68f) / 0.32f);
        float x = cos(ang) * r, z = sin(ang) * r, y = h * (0.12f + 0.70f * frac(a * 7.3f + b * 3.1f)), roll = 0, size = 1, alpha = in * out, frame = 0, stretch = 1;
        switch (way) {
            case WIND -> {                                          // streams past, close to the legs and back
                y = h * (0.06f + 0.55f * frac(a * 7.3f));
                x = cos(ang) * r * 1.1f;
                z = (0.5f - u) * 1.5f;
                stretch = 0.6f + 1.5f * sin(u * PI);
                alpha = sin(u * PI) * 0.85f;
            }
            case SINK -> {                                          // hangs for a moment, lets go, lands heavily
                float fall = Math.max(0, u - 0.22f) / 0.50f, y0 = h * (0.30f + 0.38f * frac(a * 7.3f));
                y = Math.max(0.05f, y0 * (1 - fall * fall));
                float squash = y <= 0.051f ? 1 - ease((u - 0.72f) / 0.12f) * 0.45f : 1;
                stretch = squash * (1 + 0.5f * Math.min(1, fall) * (y > 0.051f ? 1 : 0));
                alpha = in * (1 - ease((u - 0.82f) / 0.18f));
            }
            case ZIP -> {                                           // darts around in quick straight hops
                float hop = u * 4, k = (float) Math.floor(hop), q = ease((hop - k) / 0.45f);
                float a0 = ang + k * 2.4f, a1 = a0 + 2.4f, y0 = h * frac(a * 5 + k * 0.37f), y1 = h * frac(a * 5 + (k + 1) * 0.37f);
                x = lerp(q, cos(a0), cos(a1)) * r;
                z = lerp(q, sin(a0), sin(a1)) * r;
                y = 0.15f * h + 0.75f * lerp(q, y0, y1);
                size = 0.75f + 0.45f * (1 - q);
                frame = q < 1 ? 0 : 1;
            }
            case TUMBLE -> {                                        // knocked loose: a small toss, then down, spinning
                y += 0.28f * t * 0.14f * (1.9f - t * 0.095f * 1.05f);
                x *= 1 + 0.45f * u;
                z *= 1 + 0.45f * u;
                y = Math.max(0.05f, y);
                roll = side * t * 0.24f * (y > 0.051f ? 1 : 0) + a * TAU;
            }
            case RISE -> {                                          // pulled up like sparks over a fire
                y = h * 0.05f + (h * 0.35f * b + u * h * 0.95f) * (0.55f + 0.45f * u);
                x *= 1 - 0.35f * u;
                z *= 1 - 0.35f * u;
                x += 0.05f * sin(t * 0.45f + ang);
                size = 1.15f - 0.75f * u;
                frame = u * 3;
            }
            case POP -> {                                           // jumps out big, settles, floats off
                y += 0.45f * easeOut(u);
                size = pop(u);
                x *= 0.75f + 0.45f * easeOut(u);
                z *= 0.75f + 0.45f * easeOut(u);
                frame = u * 6 % 2;
            }
            case STAB -> {                                          // drives inward and vanishes
                float q = u < 0.35f ? -0.25f * ease(u / 0.35f) : lerp(ease((u - 0.35f) / 0.35f), -0.25f, 0.62f);
                x *= 1.25f - q;
                z *= 1.25f - q;
                size = 1.1f;
                roll = side * 0.25f;
                alpha = in * (1 - ease((u - 0.66f) / 0.20f));
            }
            case HOP -> {                                           // coils pushing off around the feet
                float q = frac(u * 2), up = 4 * q * (1 - q);
                y = 0.10f + 0.42f * up * (u < 0.5f ? 1 : 0.6f);
                stretch = 0.65f + 0.75f * up;
                x = cos(ang) * w * 0.85f;
                z = sin(ang) * w * 0.85f;
            }
            case WOBBLE -> {
                y = h * (0.80f + 0.28f * frac(a * 7.3f)) + 0.07f * sin(t * 0.22f + ang);
                x = cos(ang + t * 0.05f) * r * 0.95f;
                z = sin(ang + t * 0.05f) * r * 0.95f;
                roll = side * t * 0.11f;
                size = 0.85f + 0.20f * sin(t * 0.33f);
                frame = t * 0.18f % 4;
            }
            case SWAY_UP -> {
                y += 0.62f * u;
                x += 0.09f * sin(t * 0.21f + ang);
                z += 0.09f * cos(t * 0.17f + ang);
                roll = 0.28f * sin(t * 0.21f + ang);
                size = pop(u) * (1 - 0.25f * u);
                frame = u * 3;
            }
            case ORBIT -> {
                float s = ang + side * t * 0.135f;
                x = cos(s) * w * 1.02f;
                z = sin(s) * w * 1.02f;
                y = h * (0.28f + 0.42f * frac(a * 7.3f)) + 0.05f * sin(t * 0.16f + ang);
                size = in * out;
                frame = t * 0.35f % 4;
            }
            case CIRCLE_UP -> {                                     // winds upward round the body
                float s = ang + side * t * 0.17f;
                x = cos(s) * w * (0.98f - 0.22f * u);
                z = sin(s) * w * (0.98f - 0.22f * u);
                y = h * (0.02f + 0.98f * u) + 0.02f;
                frame = t * 0.42f % 4;
            }
            case BUBBLE -> {                                        // wobbles upward, swells and bursts
                y += 0.55f * u + 0.10f * u * u;
                x += 0.055f * sin(t * 0.38f + ang);
                z += 0.055f * cos(t * 0.31f + ang);
                size = (0.60f + 0.55f * u) * (u > 0.86f ? 1.35f : 1);
                stretch = 1 + 0.10f * sin(t * 0.75f);
                frame = u > 0.93f ? 3 : u > 0.86f ? 2 : t * 0.12f % 2;
                alpha = in;
            }
            case TWINKLE -> {
                float s = sin(u * PI);
                size = 0.35f + 0.95f * s * s;
                roll = side * 0.35f * u;
                alpha = s;
                frame = Math.min(2, 3 * s);
            }
            case SMOKE -> {
                y = h * 0.55f * frac(a * 7.3f) + 0.20f + 0.40f * easeOut(u);
                x *= 0.85f + 0.25f * u;
                z *= 0.85f + 0.25f * u;
                x += 0.05f * sin(t * 0.13f + ang);
                size = 0.60f + 0.85f * easeOut(u);
                roll = side * t * 0.03f + ang;
                alpha = 0.85f * in * (1 - ease((u - 0.30f) / 0.70f));
                frame = u * 4;
            }
            case HALO -> {                                          // stars wheeling slowly round the head
                float s = ang + t * 0.055f;
                x = cos(s) * w * 0.80f;
                z = sin(s) * w * 0.80f;
                y = h * 1.04f + 0.045f * sin(s * 2);
                size = 0.75f + 0.35f * sin(t * 0.38f + ang);
                frame = (float) Math.floor(1.5f + 1.45f * sin(t * 0.38f + ang));
            }
            case DRIFT_DOWN -> {
                y = h * (0.45f + 0.55f * frac(a * 7.3f)) - h * 0.55f * u;
                x += 0.13f * sin(t * 0.115f + ang);
                z += 0.10f * cos(t * 0.095f + ang);
                roll = 0.75f * sin(t * 0.115f + ang + 0.8f);
                y = Math.max(0.05f, y);
                frame = t * 0.12f % 2;
            }
            case BEAT -> {                                          // thump-thump, right by the heart
                float q = u * 2 % 1, beat = hump(q, 0.10f, 0.22f) + 0.6f * hump(q - 0.24f, 0.08f, 0.24f);
                x = cos(ang) * w * 0.74f;
                z = sin(ang) * w * 0.74f;
                y = h * (0.62f + 0.14f * frac(a * 7.3f)) + 0.10f * u;
                size = (0.72f + 0.42f * beat) * in * out;
            }
            case FLUTTER -> {                                       // spins on its stem like a seed
                y = h * (0.75f + 0.45f * frac(a * 7.3f)) - 0.70f * h * u;
                float s = ang + side * t * 0.09f;
                x = cos(s) * r;
                z = sin(s) * r;
                roll = side * t * 0.10f;
                stretch = 0.35f + 0.65f * Math.abs(cos(t * 0.17f + ang));
                y = Math.max(0.05f, y);
            }
            case FEATHER -> {                                       // rocks from side to side, slowing at each end
                float s = sin(t * 0.115f + ang), d = cos(t * 0.115f + ang);
                y = h * (0.80f + 0.35f * frac(a * 7.3f)) - 0.80f * h * u + 0.07f * s * s;
                x = cos(ang) * r + 0.24f * s * cos(b * TAU);
                z = sin(ang) * r + 0.24f * s * sin(b * TAU);
                roll = -0.62f * s + 0.10f * d;
                y = Math.max(0.05f, y);
                alpha = in * (1 - ease((u - 0.80f) / 0.20f));
            }
            case LEAP -> {                                          // arcs out of the water and back in
                float s = ang + side * u * 1.9f;
                x = cos(s) * w * 0.95f;
                z = sin(s) * w * 0.95f;
                y = 0.08f + h * 0.62f * 4 * u * (1 - u);
                roll = side * lerp(u, -0.9f, 0.9f);
                stretch = 1.1f;
            }
            case SCURRY -> {
                float s = ang + side * (t * 0.10f + 0.35f * (float) Math.floor(t * 0.16f));
                x = cos(s) * w * 0.72f;
                z = sin(s) * w * 0.72f;
                y = h * (0.10f + 0.60f * frac(a * 7.3f)) + 0.05f * Math.abs(sin(t * 0.8f)) + 0.20f * u;
                roll = side * (0.25f * sin(t * 0.9f) + 1.2f);
                frame = t * 0.5f % 2;
            }
        }
        o[X] = x;
        o[Y] = y;
        o[Z] = z;
        o[ROLL] = roll;
        o[SIZE] = Math.max(0, size);
        o[ALPHA] = Math.max(0, Math.min(1, alpha));
        o[FRAME] = Math.max(0, Math.min(frames - 1, (float) Math.floor(frame)));
        o[STRETCH] = Math.max(0.05f, stretch);
    }

    // ================================================================== small maths
    static float sin(float v) { return (float) Math.sin(v); }
    static float cos(float v) { return (float) Math.cos(v); }
    static float frac(float v) { return v - (float) Math.floor(v); }
    static float lerp(float t, float a, float b) { return a + (b - a) * t; }
    static float easeOut(float t) { t = Math.max(0, Math.min(1, t)); return 1 - (1 - t) * (1 - t); }
    static float ease(float t) { t = Math.max(0, Math.min(1, t)); return t * t * (3 - 2 * t); }
    static float hump(float t, float up, float end) { return t <= 0 || t >= end ? 0 : t < up ? ease(t / up) : 1 - ease((t - up) / (end - up)); }
    private static float pop(float u) { return u < 0.16f ? 1.25f * ease(u / 0.16f) : 1 + 0.25f * (1 - ease((u - 0.16f) / 0.16f)); }
}
