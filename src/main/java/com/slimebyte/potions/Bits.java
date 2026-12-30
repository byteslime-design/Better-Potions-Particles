package com.slimebyte.potions;

import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.Iterator;
import java.util.List;
import java.util.Set;

import com.mojang.blaze3d.vertex.VertexConsumer;

import net.minecraft.client.Camera;
import net.minecraft.client.Minecraft;
import net.minecraft.client.ParticleStatus;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.particle.Particle;
import net.minecraft.client.particle.ParticleRenderType;
import net.minecraft.client.particle.TextureSheetParticle;
import net.minecraft.client.renderer.texture.TextureAtlas;
import net.minecraft.client.renderer.texture.TextureAtlasSprite;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.util.Mth;
import net.minecraft.util.RandomSource;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;

import org.joml.Quaternionf;
import org.joml.Vector3f;

/** All the pieces the mod can scatter around: glass, drops, puddles, mist, rings, corks and effect pictures. */
public final class Bits {

    private Bits() {}

    static final String NS = "better_potions_particles";

    static TextureAtlasSprite sprite(String name) {
        return ((TextureAtlas) Minecraft.getInstance().getTextureManager().getTexture(TextureAtlas.LOCATION_PARTICLES))
                .getSprite(ResourceLocation.fromNamespaceAndPath(NS, name));
    }

    static void add(Particle p) {
        Minecraft.getInstance().particleEngine.add(p);
    }

    /** How many of n to make, given the game's particle setting and ours. */
    static int count(float n, RandomSource r) {
        ParticleStatus s = Minecraft.getInstance().options.particles().get();
        n *= PotionsConfig.amount() * (s == ParticleStatus.ALL ? 1 : s == ParticleStatus.DECREASED ? 0.5f : 0.15f);
        int whole = (int) n;
        return whole + (r.nextFloat() < n - whole ? 1 : 0);
    }

    // ================================================================== the common part
    abstract static class Bit extends TextureSheetParticle {
        boolean bright;

        Bit(ClientLevel level, double x, double y, double z, String sprite, int color) {
            super(level, x, y, z);
            if (sprite != null) setSprite(sprite(sprite));
            tint(color);
            xd = yd = zd = 0;
            gravity = 0;
            hasPhysics = false;
        }

        final void tint(int c) {
            setColor((c >> 16 & 255) / 255f, (c >> 8 & 255) / 255f, (c & 255) / 255f);
        }

        @Override
        public ParticleRenderType getRenderType() {
            return ParticleRenderType.PARTICLE_SHEET_TRANSLUCENT;
        }

        @Override
        protected int getLightColor(float pt) {
            return bright ? 0xF000F0 : super.getLightColor(pt);
        }

        /** A flat piece lying any way in the world, seen from both sides. */
        void flat(VertexConsumer out, Camera cam, float pt, Quaternionf turn, float size, float alpha) {
            if (alpha <= 0.004f) return;
            Vec3 c = cam.getPosition();
            float px = (float) (Mth.lerp(pt, xo, x) - c.x), py = (float) (Mth.lerp(pt, yo, y) - c.y), pz = (float) (Mth.lerp(pt, zo, z) - c.z);
            int light = getLightColor(pt);
            Vector3f v = new Vector3f();
            for (int s = 0; s < 2; s++) for (int i = 0; i < 4; i++) {
                int k = s == 0 ? i : 3 - i;
                float a = k == 0 || k == 3 ? -1 : 1, b = k < 2 ? -1 : 1;
                turn.transform(v.set(a * size, 0, b * size));
                corner(out, px + v.x, py + v.y, pz + v.z, a < 0 ? 0 : 1, b < 0 ? 0 : 1, alpha, light);
            }
        }

        /** A picture that faces the camera, turned by roll and stretched upward. */
        void facing(VertexConsumer out, Camera cam, double wx, double wy, double wz, float roll, float size, float tall, float alpha, int light) {
            double near = cam.getPosition().distanceTo(new Vec3(wx, wy, wz));          // never a wall of picture in your face
            alpha *= Look.ease((float) (near - 0.45 - size) / 0.8f);
            if (alpha < 0.004f) return;
            if (alpha <= 0.004f || size <= 0.001f) return;
            Vec3 c = cam.getPosition();
            Quaternionf q = new Quaternionf(cam.rotation());
            if (roll != 0) q.rotateZ(roll);
            Vector3f v = new Vector3f();
            for (int i = 0; i < 4; i++) {
                float a = i < 2 ? 1 : -1, b = i == 0 || i == 3 ? -1 : 1;
                q.transform(v.set(a * size, b * size * tall, 0));
                corner(out, (float) (wx - c.x) + v.x, (float) (wy - c.y) + v.y, (float) (wz - c.z) + v.z, a > 0 ? 1 : 0, b > 0 ? 0 : 1, alpha, light);
            }
        }

        final void corner(VertexConsumer out, float x, float y, float z, float u, float v, float alpha, int light) {
            out.addVertex(x, y, z).setUv(Mth.lerp(u, getU0(), getU1()), Mth.lerp(v, getV0(), getV1())).setColor(rCol, gCol, bCol, alpha).setLight(light);
        }

        /** These pictures can hang well away from their own centre, so be generous about what is still in view. */
        @Override
        public AABB getRenderBoundingBox(float pt) {
            return getBoundingBox().inflate(2.6);
        }

        final void moveBox(double dx, double dy, double dz) {
            setBoundingBox(getBoundingBox().move(dx, dy, dz));
            setLocationFromBoundingbox();
        }
    }

    // ================================================================== things that stay a while
    private static final ArrayDeque<Kept> ALL = new ArrayDeque<>();

    /** Shards and puddles. They only grow old while "fade away" is on, and the oldest make room for new ones. */
    abstract static class Kept extends Bit {
        private int spent;

        Kept(ClientLevel level, double x, double y, double z, String sprite, int color) {
            super(level, x, y, z, sprite, color);
            ALL.addLast(this);
            int most = PotionsConfig.SPEC.isLoaded() ? PotionsConfig.KEEP.get() : 1500;
            while (ALL.size() > most) ALL.pollFirst().remove();
        }

        /** Counts down when fading is on. False once it is gone. */
        final boolean lives() {
            age++;
            if (PotionsConfig.on(PotionsConfig.FADE) && ++spent >= fadeTime()) remove();
            return !removed;
        }

        private static int fadeTime() {
            return PotionsConfig.FADE_SECONDS.get() * 20;
        }

        /** Clear at first, then fading over the last two thirds of the time. */
        final float left(float pt) {
            if (spent == 0) return 1;
            float u = (spent + pt) / fadeTime();
            return 1 - Mth.clamp((u - 0.33f) / 0.67f, 0, 1);
        }

        static void forgetGone() {
            for (Iterator<Kept> i = ALL.iterator(); i.hasNext(); ) if (i.next().removed) i.remove();
        }

        static void forgetAll() {
            ALL.clear();
        }
    }

    // ------------------------------------------------------------------ glass
    /** Flies off spinning, bounces, comes to rest and glints now and then. Falls again if its block is mined. */
    static final class Shard extends Kept {
        private final Quaternionf turn = new Quaternionf(), was = new Quaternionf(), spin, lying;
        private final float glint;
        private int bounces, resting;

        Shard(ClientLevel level, Vec3 at, Direction face, int color, float size, float push, RandomSource r) {
            this(level, at.add(face.getStepX() * 0.08, face.getStepY() * 0.08, face.getStepZ() * 0.08), "shard_" + r.nextInt(5), color, size, r);
            xd = (face.getStepX() * 0.12 + r.nextGaussian() * 0.085) * push;
            yd = (face.getStepY() * 0.10 + 0.10 + r.nextDouble() * 0.16) * push;
            zd = (face.getStepZ() * 0.12 + r.nextGaussian() * 0.085) * push;
        }

        private Shard(ClientLevel level, Vec3 at, String sprite, int color, float size, RandomSource r) {
            super(level, at.x, at.y, at.z, sprite, color);
            quadSize = size;
            setSize(0.04f, 0.04f);
            setPos(at.x, at.y, at.z);
            glint = r.nextFloat() * Mth.TWO_PI;
            turn.rotationXYZ(r.nextFloat() * 6, r.nextFloat() * 6, r.nextFloat() * 6);
            was.set(turn);
            spin = new Quaternionf().rotationXYZ((r.nextFloat() - 0.5f) * 1.3f, (r.nextFloat() - 0.5f) * 0.9f, (r.nextFloat() - 0.5f) * 1.3f);
            lying = new Quaternionf().rotationXYZ((r.nextFloat() - 0.5f) * 0.25f, r.nextFloat() * 6, (r.nextFloat() - 0.5f) * 0.25f);
        }

        /** A cork popping out of a bottle. */
        static Shard cork(ClientLevel level, Vec3 at, Vec3 push, RandomSource r) {
            Shard s = new Shard(level, at, "cork", 0xFFFFFF, 0.045f, r);
            s.xd = push.x;
            s.yd = push.y;
            s.zd = push.z;
            return s;
        }

        private Vec3 stopped(double dx, double dy, double dz) {
            return Entity.collideBoundingBox(null, new Vec3(dx, dy, dz), getBoundingBox(), level, List.of());
        }

        @Override
        public void tick() {
            xo = x;
            yo = y;
            zo = z;
            was.set(turn);
            if (!lives()) return;
            if (resting > 0) {
                turn.slerp(lying, Math.min(1, resting * 0.22f));
                if (resting < 20) resting++;
                if (stopped(0, -0.03, 0).y < -0.02) resting = 0;                    // nothing underneath any more
                else return;
            }
            yd -= 0.036;
            Vec3 go = stopped(xd, yd, zd);
            moveBox(go.x, go.y, go.z);
            if (Math.abs(go.x - xd) > 1e-6) xd *= -0.35;
            if (Math.abs(go.z - zd) > 1e-6) zd *= -0.35;
            boolean down = yd < 0 && go.y > yd + 1e-6;
            if (down) {
                if (bounces < 3 && yd < -0.09) {
                    yd = -yd * (0.31 - bounces++ * 0.07);
                    xd *= 0.7;
                    zd *= 0.7;
                    if (bounces == 1 && random.nextInt(4) == 0) level.playLocalSound(x, y, z, SoundEvents.GLASS_HIT, SoundSource.NEUTRAL, 0.12f, 1.7f + random.nextFloat() * 0.3f, false);
                } else {
                    yd = 0;
                    xd *= 0.5;
                    zd *= 0.5;
                    if (xd * xd + zd * zd < 4e-4) {
                        resting = 1;
                        xd = zd = 0;
                        bounces = 0;
                    }
                }
            } else if (go.y != yd) yd = 0;
            xd *= 0.985;
            yd *= 0.985;
            zd *= 0.985;
            turn.mul(spin);
        }

        @Override
        public void render(VertexConsumer out, Camera cam, float pt) {
            float shine = (float) Math.pow(Math.max(0, Mth.sin((age + pt) * 0.11f + glint)), 24), r = rCol, g = gCol, b = bCol;
            rCol = Mth.lerp(shine, r, 1);
            gCol = Mth.lerp(shine, g, 1);
            bCol = Mth.lerp(shine, b, 1);
            flat(out, cam, pt, new Quaternionf(was).slerp(turn, pt), quadSize, 0.95f * left(pt));
            rCol = r;
            gCol = g;
            bCol = b;
        }
    }

    // ------------------------------------------------------------------ puddles
    /**
     * A puddle on a surface. It is cut along the edges of the blocks it lies on, so every block carries its own part:
     * mine one and only that part goes. Nothing hangs over an edge.
     */
    static final class Puddle extends Kept {
        private final Direction face;
        private final Vec3 ux, uz;                                  // the picture's two directions, lying in the surface
        private final double plane;                                 // height of the surface along the face's axis
        private final float spread;
        private final List<Part> parts = new ArrayList<>();
        private final Set<BlockPos> gone = new HashSet<>();

        /** The bit on one block: a polygon as x y z (from the middle) and u v. */
        private record Part(BlockPos on, BlockState state, float[] shape) {}

        /** force: 0 poured out softly, round and calm .. 1 smashed, all points. */
        Puddle(ClientLevel level, Vec3 at, Direction face, int color, float size, float force, RandomSource r) {
            super(level, at.x, at.y, at.z, (force < 0.34f ? "soft_" : force < 0.67f ? "splat_" : "burst_") + r.nextInt(4), color);
            this.face = face;
            quadSize = size;
            spread = Mth.lerp(force, 9, 3) + 5 * size;               // soft ones run out slowly, hard ones are there at once
            Quaternionf q = new Quaternionf(face.getRotation()).mul(new Quaternionf().rotationY(r.nextFloat() * Mth.TWO_PI));
            Vector3f a = q.transform(new Vector3f(1, 0, 0)), b = q.transform(new Vector3f(0, 0, 1));
            ux = new Vec3(a);
            uz = new Vec3(b);
            plane = at.get(face.getAxis());
            lift = 0.009f + r.nextFloat() * 0.007f;
            cut(1);
            if (parts.isEmpty()) remove();
        }

        private final float lift;

        /** The block that carries the surface at this spot. */
        private BlockPos under(int a, int b) {
            int d = Mth.floor(plane - face.getAxisDirection().getStep() * 0.01);
            return switch (face.getAxis()) {
                case X -> new BlockPos(d, a, b);
                case Y -> new BlockPos(a, d, b);
                case Z -> new BlockPos(a, b, d);
            };
        }

        private static Direction.Axis first(Direction.Axis n) { return n == Direction.Axis.X ? Direction.Axis.Y : Direction.Axis.X; }
        private static Direction.Axis second(Direction.Axis n) { return n == Direction.Axis.Z ? Direction.Axis.Y : Direction.Axis.Z; }

        /** Cuts the picture, at this much of its full size, into one part per block it touches. */
        private void cut(float grown) {
            parts.clear();
            Direction.Axis n = face.getAxis(), A = first(n), B = second(n);
            double s = quadSize * grown, reach = s * 1.42;
            Vec3 mid = new Vec3(x, y, z);
            double[] a = new double[4], b = new double[4];
            float[] u = { 0, 1, 1, 0 }, v = { 0, 0, 1, 1 };
            for (int i = 0; i < 4; i++) {
                Vec3 p = mid.add(ux.scale((u[i] * 2 - 1) * s)).add(uz.scale((v[i] * 2 - 1) * s));
                a[i] = p.get(A);
                b[i] = p.get(B);
            }
            for (int i = Mth.floor(mid.get(A) - reach); i <= Mth.floor(mid.get(A) + reach); i++) {
                for (int j = Mth.floor(mid.get(B) - reach); j <= Mth.floor(mid.get(B) + reach); j++) {
                    BlockPos on = under(i, j);
                    if (gone.contains(on)) continue;
                    BlockState st = level.getBlockState(on);
                    if (covered(on)) continue;
                    double cell = plane - on.get(n);
                    for (AABB box : st.getCollisionShape(level, on).toAabbs()) {
                        double top = face.getAxisDirection() == Direction.AxisDirection.POSITIVE ? box.max(n) : box.min(n);
                        if (Math.abs(top - cell) > 0.02) continue;
                        float[] shape = clip(a, b, u, v, i + box.min(A), i + box.max(A), j + box.min(B), j + box.max(B), A, B, n);
                        if (shape != null) parts.add(new Part(on, st, shape));
                    }
                }
            }
        }

        /** Something solid was put right on top. */
        private boolean covered(BlockPos on) {
            BlockPos front = on.relative(face);
            return level.getBlockState(front).isCollisionShapeFullBlock(level, front);
        }

        private float[] clip(double[] a, double[] b, float[] u, float[] v, double a0, double a1, double b0, double b1, Direction.Axis A, Direction.Axis B, Direction.Axis n) {
            double[] in = new double[64], out = new double[64];
            int m = 4;
            for (int i = 0; i < 4; i++) {
                in[i * 4] = a[i];
                in[i * 4 + 1] = b[i];
                in[i * 4 + 2] = u[i];
                in[i * 4 + 3] = v[i];
            }
            for (int side = 0; side < 4 && m > 0; side++) {
                int c = side / 2, k = 0;
                double sign = side % 2 == 0 ? 1 : -1, at = side == 0 ? a0 : side == 1 ? a1 : side == 2 ? b0 : b1;
                for (int i = 0; i < m; i++) {
                    int p = i * 4, q = (i + 1) % m * 4;
                    double dp = (in[p + c] - at) * sign, dq = (in[q + c] - at) * sign;
                    if (dp >= 0) {
                        System.arraycopy(in, p, out, k, 4);
                        k += 4;
                    }
                    if (dp >= 0 != dq >= 0) {
                        double t = dp / (dp - dq);
                        for (int e = 0; e < 4; e++) out[k + e] = in[p + e] + (in[q + e] - in[p + e]) * t;
                        k += 4;
                    }
                }
                double[] swap = in;
                in = out;
                out = swap;
                m = k / 4;
            }
            if (m < 3) return null;
            float[] r = new float[m * 5];
            double up = face.getAxisDirection().getStep() * lift;
            for (int i = 0; i < m; i++) {
                double[] w = new double[3];
                w[A.ordinal()] = in[i * 4] - (A == Direction.Axis.X ? x : A == Direction.Axis.Y ? y : z);
                w[B.ordinal()] = in[i * 4 + 1] - (B == Direction.Axis.X ? x : B == Direction.Axis.Y ? y : z);
                w[n.ordinal()] = up;
                for (int c = 0; c < 3; c++) r[i * 5 + c] = (float) w[c];
                r[i * 5 + 3] = (float) in[i * 4 + 2];
                r[i * 5 + 4] = (float) in[i * 4 + 3];
            }
            return r;
        }

        @Override
        public void tick() {
            xo = x;
            yo = y;
            zo = z;
            if (!lives()) return;
            boolean again = age <= spread + 1;
            for (Part p : parts) {
                BlockState now = level.getBlockState(p.on);
                if (now == p.state && !covered(p.on)) continue;
                again = true;
                if (!holds(p.on, now)) {
                    gone.add(p.on);
                    for (int i = 0; i < 2; i++) add(new Drop(level, new Vec3(x + p.shape[0], y + p.shape[1], z + p.shape[2]), new Vec3(random.nextGaussian() * 0.03, 0.02, random.nextGaussian() * 0.03), color(), 0.03f, false, random));
                }
            }
            if (again) cut(grown(age));
            if (parts.isEmpty()) remove();
        }

        /** Does this block still have a surface where the puddle lies? */
        private boolean holds(BlockPos on, BlockState st) {
            if (covered(on)) return false;
            double cell = plane - on.get(face.getAxis());
            for (AABB box : st.getCollisionShape(level, on).toAabbs()) {
                double top = face.getAxisDirection() == Direction.AxisDirection.POSITIVE ? box.max(face.getAxis()) : box.min(face.getAxis());
                if (Math.abs(top - cell) <= 0.02) return true;
            }
            return false;
        }

        private int color() {
            return (int) (rCol * 255) << 16 | (int) (gCol * 255) << 8 | (int) (bCol * 255);
        }

        private float grown(float t) {
            return 0.40f + 0.60f * Look.easeOut(t / spread);
        }

        @Override
        public void render(VertexConsumer out, Camera cam, float pt) {
            if (age + pt < spread + 1) cut(grown(age + pt));
            float alpha = 0.88f * left(pt);
            if (alpha <= 0.004f) return;
            Vec3 c = cam.getPosition();
            float px = (float) (x - c.x), py = (float) (y - c.y), pz = (float) (z - c.z);
            int light = getLightColor(pt);
            for (Part p : parts) {
                float[] s = p.shape;
                for (int i = 1; i + 1 < s.length / 5; i++) {
                    int[] order = { 0, i, i + 1, i + 1, i + 1, i + 1, i, 0 };                 // both sides
                    for (int k : order) corner(out, px + s[k * 5], py + s[k * 5 + 1], pz + s[k * 5 + 2], s[k * 5 + 3], s[k * 5 + 4], alpha, light);
                }
            }
        }

        @Override
        protected int getLightColor(float pt) {
            BlockPos p = BlockPos.containing(x + face.getStepX() * 0.1, y + face.getStepY() * 0.1, z + face.getStepZ() * 0.1);
            return bright ? 0xF000F0 : net.minecraft.client.renderer.LevelRenderer.getLightColor(level, p);
        }
    }

    // ================================================================== things that pass
    /** A drop of liquid. Stretches as it falls and may leave a small spot where it lands. */
    static final class Drop extends Bit {
        private final boolean stains;

        Drop(ClientLevel level, Vec3 at, Vec3 v, int color, float size, boolean stains, RandomSource r) {
            super(level, at.x, at.y, at.z, "drop_tint", Shades.mix(color, r.nextBoolean() ? 0xFFFFFF : 0x000000, r.nextFloat() * 0.22f));
            xd = v.x;
            yd = v.y;
            zd = v.z;
            quadSize = size;
            this.stains = stains;
            lifetime = 40 + r.nextInt(20);
            setSize(0.03f, 0.03f);
            setPos(at.x, at.y, at.z);
        }

        @Override
        public void tick() {
            xo = x;
            yo = y;
            zo = z;
            if (age++ >= lifetime) {
                remove();
                return;
            }
            yd -= 0.042;
            Vec3 go = Entity.collideBoundingBox(null, new Vec3(xd, yd, zd), getBoundingBox(), level, List.of());
            moveBox(go.x, go.y, go.z);
            Direction hit = go.y > yd + 1e-6 && yd < 0 ? Direction.UP : Math.abs(go.x - xd) > 1e-6 ? (xd > 0 ? Direction.WEST : Direction.EAST)
                    : Math.abs(go.z - zd) > 1e-6 ? (zd > 0 ? Direction.NORTH : Direction.SOUTH) : null;
            if (hit != null) {
                if (stains && PotionsConfig.on(PotionsConfig.PUDDLES)) {
                    Vec3 at = new Vec3(x - hit.getStepX() * 0.015, hit == Direction.UP ? getBoundingBox().minY : y, z - hit.getStepZ() * 0.015);
                    int c = (int) (rCol * 255) << 16 | (int) (gCol * 255) << 8 | (int) (bCol * 255);
                    add(new Puddle(level, at, hit, c, 0.07f + random.nextFloat() * 0.07f, 0, random));
                }
                remove();
                return;
            }
            xd *= 0.98;
            yd *= 0.98;
            zd *= 0.98;
        }

        @Override
        public void render(VertexConsumer out, Camera cam, float pt) {
            float speed = (float) Math.min(1, Math.sqrt(xd * xd + yd * yd + zd * zd) * 3.2);
            facing(out, cam, Mth.lerp(pt, xo, x), Mth.lerp(pt, yo, y), Mth.lerp(pt, zo, z), 0, quadSize * (1 - 0.25f * speed), 1 + 0.9f * speed, 0.95f, getLightColor(pt));
        }
    }

    /** Low mist: swells, drifts, thins out. */
    static final class Mist extends Bit {
        private final float size, most;

        Mist(ClientLevel level, Vec3 at, Vec3 v, int color, float size, int life, float alpha, RandomSource r) {
            super(level, at.x, at.y, at.z, "mist_0", Shades.mix(color, 0xFFFFFF, 0.12f + r.nextFloat() * 0.25f));
            xd = v.x;
            yd = v.y;
            zd = v.z;
            this.size = size;
            most = alpha;
            lifetime = life;
            friction = 0.90f;
            roll = oRoll = r.nextInt(4) * Mth.HALF_PI;
        }

        @Override
        public void tick() {
            super.tick();
            if (!removed) setSprite(sprite("mist_" + Math.min(3, age * 4 / lifetime)));
        }

        @Override
        public void render(VertexConsumer out, Camera cam, float pt) {
            float u = (age + pt) / lifetime;
            facing(out, cam, Mth.lerp(pt, xo, x), Mth.lerp(pt, yo, y), Mth.lerp(pt, zo, z), roll, size * (0.45f + 0.75f * Look.easeOut(u)), 0.8f,
                    most * Look.ease(u / 0.18f) * (1 - Look.ease((u - 0.35f) / 0.65f)), getLightColor(pt));
        }
    }

    /** A ring that runs outward, flat on a surface or facing you. */
    static final class Ring extends Bit {
        private final Quaternionf turn;
        private final float from, to, most;

        Ring(ClientLevel level, Vec3 at, Direction face, int color, float from, float to, int life, float alpha) {
            super(level, at.x + face.getStepX() * 0.03, at.y + face.getStepY() * 0.03, at.z + face.getStepZ() * 0.03, "ring", color);
            turn = face.getRotation();
            this.from = from;
            this.to = to;
            most = alpha;
            lifetime = life;
        }

        @Override
        public void render(VertexConsumer out, Camera cam, float pt) {
            float u = Math.min(1, (age + pt) / lifetime);
            flat(out, cam, pt, turn, Mth.lerp(Look.easeOut(u), from, to), most * (1 - Look.ease(u)));
        }
    }

    // ================================================================== effect pictures
    /** One picture of an effect, moving the way that effect moves. */
    static final class Sign extends Bit {
        private final Look look;
        private final TextureAtlasSprite[] frames;
        private final LivingEntity body;
        private final float a, b, w, h, turn, scale;
        private final double bx, by, bz;
        private final float[] o = new float[8];

        /** Around a body. */
        Sign(ClientLevel level, Look look, LivingEntity body, int color, float scale, RandomSource r) {
            this(level, look, body, body.getX(), body.getY(), body.getZ(), Math.max(0.35f, body.getBbWidth()), body.getBbHeight(),
                    look == Look.SPEED ? heading(body) : body.yBodyRot, color, scale, r);
        }

        /** Around a place in the world. */
        Sign(ClientLevel level, Look look, Vec3 at, float w, float h, int color, float scale, RandomSource r) {
            this(level, look, null, at.x, at.y, at.z, w, h, r.nextFloat() * 360, color, scale, r);
        }

        private Sign(ClientLevel level, Look look, LivingEntity body, double x, double y, double z, float w, float h, float yaw, int color, float scale, RandomSource r) {
            super(level, x, y, z, null, look == Look.OTHER || look == Look.WATER ? color : 0xFFFFFF);
            this.look = look;
            this.body = look.follows() ? body : null;
            bx = x;
            by = y;
            bz = z;
            this.w = w;
            this.h = h;
            this.scale = scale;
            turn = -yaw * Mth.DEG_TO_RAD;
            a = r.nextFloat();
            b = r.nextFloat();
            frames = new TextureAtlasSprite[look.frames];
            for (int i = 0; i < frames.length; i++) frames[i] = sprite(frames.length == 1 ? look.sprite : look.sprite + "_" + i);
            setSprite(frames[0]);
            lifetime = Math.max(4, Math.round(look.life * (0.85f + 0.3f * r.nextFloat())));
            bright = look.glow;
        }

        private static float heading(LivingEntity e) {
            double dx = e.getX() - e.xo, dz = e.getZ() - e.zo;
            return dx * dx + dz * dz < 1e-4 ? e.yBodyRot : (float) (Mth.atan2(dz, dx) * Mth.RAD_TO_DEG) - 90;
        }

        @Override
        public void tick() {
            if (age++ >= lifetime || body != null && body.isRemoved()) remove();
            if (body != null) {                                     // so light and culling follow along
                setPos(body.getX(), body.getY() + h * 0.5, body.getZ());
            }
        }

        @Override
        public void render(VertexConsumer out, Camera cam, float pt) {
            look.at(a, b, Math.min(1, (age + pt) / lifetime), w, h, o);
            setSprite(frames[(int) o[Look.FRAME]]);
            double x = bx, y = by, z = bz;
            if (body != null) {
                x = Mth.lerp(pt, body.xo, body.getX());
                y = Mth.lerp(pt, body.yo, body.getY());
                z = Mth.lerp(pt, body.zo, body.getZ());
            }
            float c = Mth.cos(turn), s = Mth.sin(turn);
            x += o[Look.X] * c + o[Look.Z] * s;
            y += o[Look.Y];
            z += -o[Look.X] * s + o[Look.Z] * c;
            float size = look.size * scale * o[Look.SIZE];
            if (look.way == Look.Way.WIND) {                         // lies along the wind instead of facing you
                Vec3 eye = cam.getPosition();
                Vector3f along = new Vector3f(s, 0, c).mul(size * o[Look.STRETCH]);
                Vector3f to = new Vector3f((float) (eye.x - x), (float) (eye.y - y), (float) (eye.z - z)), across = to.cross(along, new Vector3f());
                if (across.lengthSquared() < 1e-6f) return;
                across.normalize(size * 0.95f);
                int light = getLightColor(pt);
                for (int side = 0; side < 2; side++) for (int i = 0; i < 4; i++) {
                    int k = side == 0 ? i : 3 - i;
                    float p = k < 2 ? -1 : 1, q = k == 0 || k == 3 ? -1 : 1;
                    corner(out, (float) (x - eye.x) + along.x * p + across.x * q, (float) (y - eye.y) + across.y * q, (float) (z - eye.z) + along.z * p + across.z * q,
                            p < 0 ? 0 : 1, q < 0 ? 0 : 1, o[Look.ALPHA], light);
                }
                return;
            }
            facing(out, cam, x, y + size * 0.5f, z, o[Look.ROLL], size, o[Look.STRETCH], o[Look.ALPHA], getLightColor(pt));
        }
    }
}
