package com.slimebyte.potions;

import java.util.Arrays;

/**
 * The liquid in a bottle, as real geometry.
 *
 * The inside of a bottle is a stack of rings. Whatever way the bottle is held, the liquid fills it up to one flat
 * surface that faces "up" in the world, placed so the amount never changes. No Minecraft classes in here, so the
 * same code can be drawn and checked outside the game.
 */
public final class Liquid {

    /** Where finished corners go: position in pixels, texture position, depth 0 (surface) .. 1 (deepest), and the normal. */
    public interface Out {
        void vertex(float x, float y, float z, float u, float v, float depth, boolean surface, float nx, float ny, float nz);
    }

    private static final int SIDES = 12;
    private static final float[] COS = new float[SIDES + 1], SIN = new float[SIDES + 1];

    static {
        for (int i = 0; i <= SIDES; i++) {
            COS[i] = (float) Math.cos((i + 0.5) * 2 * Math.PI / SIDES);
            SIN[i] = (float) Math.sin((i + 0.5) * 2 * Math.PI / SIDES);
        }
    }

    /** The inside of one kind of bottle: heights and radii in pixels, and how high it is filled when full. */
    public static final class Shape {
        final float[] y, r;
        final float full;                                           // share of the whole inside that a full bottle uses
        private final float[] px, py, pz, on;                       // points spread evenly through the inside, to weigh it

        public Shape(float level, float... yr) {
            int n = yr.length / 2;
            y = new float[n];
            r = new float[n];
            for (int i = 0; i < n; i++) {
                y[i] = yr[i * 2];
                r[i] = yr[i * 2 + 1];
            }
            float[] a = new float[3000];
            int k = 0;
            for (float h = y[0] + 0.25f; h < y[n - 1]; h += 0.5f) {
                float R = radius(h);
                for (float x = -5.5f; x <= 5.5f; x += 0.9f) for (float z = -5.5f; z <= 5.5f; z += 0.9f) {
                    if (x * x + z * z < R * R && k + 3 <= a.length) {
                        a[k++] = x;
                        a[k++] = h;
                        a[k++] = z;
                    }
                }
            }
            int m = k / 3, below = 0;
            px = new float[m];
            py = new float[m];
            pz = new float[m];
            on = new float[m];
            for (int i = 0; i < m; i++) {
                px[i] = a[i * 3];
                py[i] = a[i * 3 + 1];
                pz[i] = a[i * 3 + 2];
                if (py[i] < level) below++;
            }
            full = below / (float) m;
        }

        public float radius(float h) {
            for (int i = 0; i + 1 < y.length; i++) if (h <= y[i + 1]) return r[i] + (r[i + 1] - r[i]) * Math.max(0, h - y[i]) / (y[i + 1] - y[i]);
            return 0;
        }

        /** How far along "up" the surface lies, for this amount of liquid (0 empty .. 1 full). */
        public float level(float ux, float uy, float uz, float amount) {
            for (int i = 0; i < on.length; i++) on[i] = px[i] * ux + py[i] * uy + pz[i] * uz;
            Arrays.sort(on);
            float at = amount * full * (on.length - 1);
            int i = Math.min(on.length - 2, (int) at);
            // the points come in layers half a pixel apart; average a few neighbours so the surface glides
            float sum = 0;
            int n = 0, w = Math.max(4, on.length / 40);
            for (int k = Math.max(0, i - w); k <= Math.min(on.length - 1, i + w); k++, n++) sum += on[k];
            return sum / n;
        }

        public float lowest(float ux, float uy, float uz) {
            float m = 99;
            for (int i = 0; i < px.length; i++) m = Math.min(m, px[i] * ux + py[i] * uy + pz[i] * uz);
            return m - 0.4f;
        }
    }

    // reused scratch space: one polygon in, one polygon out, and the points where the surface cuts through
    private static final float[] IN = new float[48], OUT = new float[48], CUT = new float[96];
    private static int cuts;

    /** Builds the liquid. "up" is a unit vector in the bottle's own space, s how far along it the surface lies. */
    public static void build(Shape b, float ux, float uy, float uz, float s, Out out) {
        float low = b.lowest(ux, uy, uz), tall = Math.max(0.5f, s - low);
        int n = b.y.length;
        for (int i = 0; i + 1 < n; i++) {
            float y0 = b.y[i], y1 = b.y[i + 1], r0 = b.r[i], r1 = b.r[i + 1];
            cuts = 0;
            float slope = (r0 - r1) / (y1 - y0), sl = (float) Math.sqrt(1 + slope * slope);
            for (int k = 0; k < SIDES; k++) {
                float cx = (COS[k] + COS[k + 1]) / 2, cz = (SIN[k] + SIN[k + 1]) / 2, cl = (float) Math.sqrt(cx * cx + cz * cz);
                put(0, r0 * COS[k], y0, r0 * SIN[k]);
                put(1, r1 * COS[k], y1, r1 * SIN[k]);
                put(2, r1 * COS[k + 1], y1, r1 * SIN[k + 1]);
                put(3, r0 * COS[k + 1], y0, r0 * SIN[k + 1]);
                face(4, ux, uy, uz, s, tall, out, cx / cl / sl, slope / sl, cz / cl / sl, k, false, true);
            }
            if (i == 0) ring(y0, r0, ux, uy, uz, s, tall, out, -1, true);
            else ring(y0, r0, ux, uy, uz, s, tall, null, -1, false);  // only to find where the surface crosses it
            if (i == n - 2) ring(y1, r1, ux, uy, uz, s, tall, out, 1, true);
            surface(ux, uy, uz, out);
        }
    }

    private static void ring(float y, float r, float ux, float uy, float uz, float s, float tall, Out out, int ny, boolean draw) {
        for (int k = 0; k < SIDES; k++) put(ny < 0 ? k : SIDES - 1 - k, r * COS[k], y, r * SIN[k]);
        face(SIDES, ux, uy, uz, s, tall, draw ? out : null, 0, ny, 0, 0, true, false);
    }

    private static void put(int i, float x, float y, float z) {
        IN[i * 3] = x;
        IN[i * 3 + 1] = y;
        IN[i * 3 + 2] = z;
    }

    /** Keeps the part of a face that is under the surface. */
    private static void face(int n, float ux, float uy, float uz, float s, float tall, Out out, float nx, float ny, float nz, int k, boolean flat, boolean remember) {
        int m = 0;
        for (int i = 0; i < n; i++) {
            int a = i * 3, b = (i + 1) % n * 3;
            float da = IN[a] * ux + IN[a + 1] * uy + IN[a + 2] * uz - s, db = IN[b] * ux + IN[b + 1] * uy + IN[b + 2] * uz - s;
            if (da <= 0) {
                System.arraycopy(IN, a, OUT, m, 3);
                m += 3;
            }
            if (da <= 0 != db <= 0) {
                float t = da / (da - db);
                for (int c = 0; c < 3; c++) OUT[m + c] = IN[a + c] + (IN[b + c] - IN[a + c]) * t;
                if (remember && cuts + 3 <= CUT.length) {
                    System.arraycopy(OUT, m, CUT, cuts, 3);
                    cuts += 3;
                }
                m += 3;
            }
        }
        // where a slab's flat top or bottom crosses the surface is already found by the sides next to it
        if (out == null || m < 9) return;
        for (int i = 1; i + 1 < m / 3; i++) {
            int[] v = { 0, i, i + 1, i + 1 };
            for (int q : v) {
                float x = OUT[q * 3], y = OUT[q * 3 + 1], z = OUT[q * 3 + 2];
                float along = flat ? x : (float) Math.atan2(z, x) * 4.5f;
                out.vertex(x, y, z, along / 16, (flat ? z : y) / 16, Math.min(1, Math.max(0, (s - x * ux - y * uy - z * uz) / tall)), false, nx, ny, nz);
            }
        }
    }

    /** The flat top of the liquid inside one ring of the bottle. */
    private static void surface(float ux, float uy, float uz, Out out) {
        int n = cuts / 3;
        if (n < 3) return;
        float mx = 0, my = 0, mz = 0;
        for (int i = 0; i < n; i++) {
            mx += CUT[i * 3] / n;
            my += CUT[i * 3 + 1] / n;
            mz += CUT[i * 3 + 2] / n;
        }
        // two directions lying in the surface, to sort the corners around its middle
        float ax = Math.abs(ux) < 0.7f ? 1 : 0, az = 1 - ax, d = ax * ux + az * uz;
        float bx = ax - d * ux, by = -d * uy, bz = az - d * uz, l = (float) Math.sqrt(bx * bx + by * by + bz * bz);
        bx /= l;
        by /= l;
        bz /= l;
        float cx = uy * bz - uz * by, cy = uz * bx - ux * bz, cz = ux * by - uy * bx;
        Integer[] order = new Integer[n];
        float[] angle = new float[n];
        for (int i = 0; i < n; i++) {
            float x = CUT[i * 3] - mx, y = CUT[i * 3 + 1] - my, z = CUT[i * 3 + 2] - mz;
            angle[i] = (float) Math.atan2(x * cx + y * cy + z * cz, x * bx + y * by + z * bz);
            order[i] = i;
        }
        Arrays.sort(order, (p, q) -> Float.compare(angle[p], angle[q]));
        for (int i = 0; i < n; i++) {
            int a = order[i] * 3, b = order[(i + 1) % n] * 3;
            for (int q = 0; q < 4; q++) {
                float x = q == 0 ? mx : q == 1 ? CUT[b] : CUT[a], y = q == 0 ? my : q == 1 ? CUT[b + 1] : CUT[a + 1], z = q == 0 ? mz : q == 1 ? CUT[b + 2] : CUT[a + 2];
                out.vertex(x, y, z, (x * bx + y * by + z * bz) / 16, (x * cx + y * cy + z * cz) / 16, 0, true, ux, uy, uz);
            }
        }
    }

    // ================================================================== sloshing
    /**
     * Makes the surface lag behind. The liquid is a weight on a soft spring that chases the bottle: move it and the
     * surface tips the other way, swings past level a few times and settles.
     */
    public static final class Slosh {
        private float bx, by, bz, vx, vy, vz;
        private double px, py, pz;                                  // exact, so it stays calm far away from spawn
        private float last = Float.NaN;
        public final float[] up = { 0, 1, 0 };
        public float stir;                                          // how excited the liquid is, 0 calm .. 1

        /** Call once per frame with the bottle's place in the world (blocks) and the time in seconds. */
        public void move(double x, double y, double z, float now) {
            float dt = now - last;
            if (!(dt >= 0 && dt < 0.25f) || Math.abs(x - px) + Math.abs(y - py) + Math.abs(z - pz) > 3) {
                bx = by = bz = vx = vy = vz = stir = 0;
                px = x;
                py = y;
                pz = z;
                last = now;
                up[0] = up[2] = 0;
                up[1] = 1;
                return;
            }
            if (dt < 1e-4f) return;
            last = now;
            float sx = (float) (x - px) / dt, sy = (float) (y - py) / dt, sz = (float) (z - pz) / dt;
            px = x;
            py = y;
            pz = z;
            // b is where the weight hangs compared to the bottle. At a steady speed both move together and it stays level.
            int steps = 1 + (int) (dt / 0.006f);
            float h = dt / steps, k = 170, damp = 3.6f;
            for (int i = 0; i < steps; i++) {
                vx += (-k * bx - damp * (vx - sx)) * h;
                vy += (-k * by - damp * (vy - sy)) * h;
                vz += (-k * bz - damp * (vz - sz)) * h;
                bx += (vx - sx) * h;
                by += (vy - sy) * h;
                bz += (vz - sz) * h;
            }
            float tx = clamp(-bx * 7f, 0.8f), tz = clamp(-bz * 7f, 0.8f), l = (float) Math.sqrt(1 + tx * tx + tz * tz);
            up[0] = tx / l;
            up[1] = 1 / l;
            up[2] = tz / l;
            stir += (Math.min(1, (Math.abs(bx) + Math.abs(by) + Math.abs(bz)) * 5) - stir) * Math.min(1, dt * 5);
        }

        private static float clamp(float v, float m) { return m * (float) Math.tanh(v / m); }
    }
}
