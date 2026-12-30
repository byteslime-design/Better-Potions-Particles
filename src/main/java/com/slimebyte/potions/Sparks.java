package com.slimebyte.potions;

import com.mojang.blaze3d.vertex.VertexConsumer;

import net.minecraft.client.Camera;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.particle.CritParticle;
import net.minecraft.client.particle.FlameParticle;
import net.minecraft.client.particle.HeartParticle;
import net.minecraft.client.particle.HugeExplosionParticle;
import net.minecraft.client.particle.HugeExplosionSeedParticle;
import net.minecraft.client.particle.Particle;
import net.minecraft.client.particle.ParticleProvider;
import net.minecraft.client.particle.SuspendedTownParticle;
import net.minecraft.client.particle.TotemParticle;
import net.minecraft.client.renderer.texture.TextureAtlasSprite;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.core.particles.SimpleParticleType;
import net.minecraft.util.Mth;
import net.minecraft.util.RandomSource;
import net.minecraft.world.phys.Vec3;

import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.RegisterParticleProvidersEvent;

import org.joml.Quaternionf;

/** Better versions of particles you see all the time: hearts, crits, flames, totems and explosions. */
public final class Sparks {

    private Sparks() {}

    private interface Make {
        Particle at(ClientLevel l, double x, double y, double z, double a, double b, double c, RandomSource r);
    }

    /** Ours when the setting is on, the game's own when it is off. */
    private record Swap(Make ours, ParticleProvider<SimpleParticleType> old) implements ParticleProvider<SimpleParticleType> {
        @Override
        public Particle createParticle(SimpleParticleType o, ClientLevel l, double x, double y, double z, double a, double b, double c) {
            return PotionsConfig.on(PotionsConfig.SPARKS) ? ours.at(l, x, y, z, a, b, c, l.random) : old.createParticle(o, l, x, y, z, a, b, c);
        }
    }

    @EventBusSubscriber(modid = "better_potions_particles", bus = EventBusSubscriber.Bus.MOD, value = Dist.CLIENT)
    public static final class Setup {
        @SubscribeEvent
        public static void onProviders(RegisterParticleProvidersEvent e) {
            e.registerSpriteSet(ParticleTypes.HEART, s -> new Swap((l, x, y, z, a, b, c, r) -> new Floaty(l, x, y, z, "heart", 0xFFFFFF, 0.15f, 30, 0.045f, true, r), new HeartParticle.Provider(s)));
            e.registerSpriteSet(ParticleTypes.ANGRY_VILLAGER, s -> new Swap((l, x, y, z, a, b, c, r) -> new Floaty(l, x, y + 0.5, z, "storm", 0xFFFFFF, 0.16f, 26, 0.025f, false, r), new HeartParticle.AngryVillagerProvider(s)));
            e.registerSpriteSet(ParticleTypes.HAPPY_VILLAGER, s -> new Swap((l, x, y, z, a, b, c, r) -> new Floaty(l, x, y, z, "emerald_" + r.nextInt(2), 0xFFFFFF, 0.065f, 24, 0.018f, true, r), new SuspendedTownParticle.HappyVillagerProvider(s)));
            e.registerSpriteSet(ParticleTypes.CRIT, s -> new Swap((l, x, y, z, a, b, c, r) -> new Star(l, x, y, z, a, b, c, "crit", 0xFFFFFF, 0.115f, r), new CritParticle.Provider(s)));
            e.registerSpriteSet(ParticleTypes.ENCHANTED_HIT, s -> new Swap((l, x, y, z, a, b, c, r) -> new Star(l, x, y, z, a, b, c, "magic", 0xFFFFFF, 0.115f, r), new CritParticle.MagicProvider(s)));
            e.registerSpriteSet(ParticleTypes.DAMAGE_INDICATOR, s -> new Swap((l, x, y, z, a, b, c, r) -> new Star(l, x, y, z, a, b + 1, c, "heart", 0x9A6A72, 0.10f, r), new CritParticle.DamageIndicatorProvider(s)));
            e.registerSpriteSet(ParticleTypes.FLAME, s -> new Swap((l, x, y, z, a, b, c, r) -> new Fire(l, x, y, z, a, b, c, "flame_", 0.115f, r), new FlameParticle.Provider(s)));
            e.registerSpriteSet(ParticleTypes.SMALL_FLAME, s -> new Swap((l, x, y, z, a, b, c, r) -> new Fire(l, x, y, z, a, b, c, "flame_", 0.060f, r), new FlameParticle.SmallFlameProvider(s)));
            e.registerSpriteSet(ParticleTypes.SOUL_FIRE_FLAME, s -> new Swap((l, x, y, z, a, b, c, r) -> new Fire(l, x, y, z, a, b, c, "soulflame_", 0.115f, r), new FlameParticle.Provider(s)));
            e.registerSpriteSet(ParticleTypes.TOTEM_OF_UNDYING, s -> new Swap(Confetti::new, new TotemParticle.Provider(s)));
            e.registerSpriteSet(ParticleTypes.EXPLOSION, s -> new Swap((l, x, y, z, a, b, c, r) -> boom(l, new Vec3(x, y, z), 0.45f, r), new HugeExplosionParticle.Provider(s)));
            HugeExplosionSeedParticle.Provider seed = new HugeExplosionSeedParticle.Provider();
            e.registerSpecial(ParticleTypes.EXPLOSION_EMITTER, new Swap((l, x, y, z, a, b, c, r) -> boom(l, new Vec3(x, y, z), 1, r), seed));
        }
    }

    // ================================================================== the particles
    /** Pops in, sways upward, thins out. */
    private static final class Floaty extends Bits.Bit {
        private final float size, phase, sway;

        Floaty(ClientLevel l, double x, double y, double z, String sprite, int color, float size, int life, float rise, boolean bright, RandomSource r) {
            super(l, x, y, z, sprite, color);
            this.size = size * (0.85f + 0.3f * r.nextFloat());
            this.bright = bright;
            lifetime = life + r.nextInt(8);
            phase = r.nextFloat() * Mth.TWO_PI;
            sway = 0.05f + 0.04f * r.nextFloat();
            yd = rise;
            friction = 0.94f;
        }

        @Override
        public void render(VertexConsumer out, Camera cam, float pt) {
            float t = age + pt, u = t / lifetime, pop = u < 0.14f ? 1.25f * Look.ease(u / 0.14f) : 1 + 0.25f * (1 - Look.ease((u - 0.14f) / 0.14f));
            facing(out, cam, Mth.lerp(pt, xo, x) + sway * Mth.sin(t * 0.2f + phase), Mth.lerp(pt, yo, y), Mth.lerp(pt, zo, z) + sway * Mth.cos(t * 0.17f + phase),
                    0.22f * Mth.sin(t * 0.2f + phase), size * pop, 1, 1 - Look.ease((u - 0.7f) / 0.3f), getLightColor(pt));
        }
    }

    /** A hit spark: bursts out fast, brakes, spins and winks out. */
    private static final class Star extends Bits.Bit {
        private final float size, spin, start;

        Star(ClientLevel l, double x, double y, double z, double a, double b, double c, String sprite, int color, float size, RandomSource r) {
            super(l, x, y, z, sprite, color);
            xd = a * 0.45 + (r.nextFloat() - 0.5f) * 0.06;
            yd = b * 0.45 + 0.03;
            zd = c * 0.45 + (r.nextFloat() - 0.5f) * 0.06;
            this.size = size * (0.7f + 0.6f * r.nextFloat());
            spin = (r.nextFloat() - 0.5f) * 0.5f;
            start = r.nextFloat() * 1.6f;
            lifetime = 9 + r.nextInt(8);
            friction = 0.80f;
            gravity = 0.25f;
            bright = true;
        }

        @Override
        public void render(VertexConsumer out, Camera cam, float pt) {
            float t = age + pt, u = Math.min(1, t / lifetime);
            facing(out, cam, Mth.lerp(pt, xo, x), Mth.lerp(pt, yo, y), Mth.lerp(pt, zo, z), start + spin * t, size * (u < 0.2f ? 0.6f + 2.4f * u : 1.08f * (1 - Look.ease((u - 0.2f) / 0.8f) * 0.8f)), 1, 1, 0xF000F0);
        }
    }

    /** A flame that really flickers. */
    private static final class Fire extends Bits.Bit {
        private final TextureAtlasSprite[] frames = new TextureAtlasSprite[4];
        private final float size;
        private final int start;

        Fire(ClientLevel l, double x, double y, double z, double a, double b, double c, String sprite, float size, RandomSource r) {
            super(l, x, y, z, sprite + "0", 0xFFFFFF);
            for (int i = 0; i < 4; i++) frames[i] = Bits.sprite(sprite + i);
            xd = a + (r.nextFloat() - 0.5f) * 0.004;
            yd = b;
            zd = c + (r.nextFloat() - 0.5f) * 0.004;
            this.size = size * (0.9f + 0.2f * r.nextFloat());
            start = r.nextInt(4);
            lifetime = (int) (8 / (r.nextFloat() * 0.8 + 0.2)) + 4;
            friction = 0.96f;
            bright = true;
        }

        @Override
        public void render(VertexConsumer out, Camera cam, float pt) {
            float t = age + pt, u = Math.min(1, t / lifetime);
            setSprite(frames[(start + (int) (t / 2.5f)) % 4]);
            facing(out, cam, Mth.lerp(pt, xo, x), Mth.lerp(pt, yo, y), Mth.lerp(pt, zo, z), 0, size * (1 - 0.55f * u * u), 1 + 0.08f * Mth.sin(t * 0.9f + start), 1, 0xF000F0);
        }
    }

    /** Paper that tumbles and flutters down. */
    private static final class Confetti extends Bits.Bit {
        private final Quaternionf turn = new Quaternionf(), was = new Quaternionf(), spin;
        private final float phase;

        Confetti(ClientLevel l, double x, double y, double z, double a, double b, double c, RandomSource r) {
            super(l, x, y, z, "confetti_" + r.nextInt(4), r.nextInt(4) == 0 ? 0xF2D43A : r.nextInt(3) == 0 ? 0xD8FFB0 : r.nextBoolean() ? 0x3FBF3A : 0x8BE04A);
            xd = a * 1.05;
            yd = b * 1.05;
            zd = c * 1.05;
            quadSize = 0.055f + 0.035f * r.nextFloat();
            phase = r.nextFloat() * 6;
            lifetime = 60 + r.nextInt(30);
            hasPhysics = true;
            turn.rotationXYZ(r.nextFloat() * 6, r.nextFloat() * 6, r.nextFloat() * 6);
            was.set(turn);
            spin = new Quaternionf().rotationXYZ((r.nextFloat() - 0.5f) * 0.7f, (r.nextFloat() - 0.5f) * 0.5f, (r.nextFloat() - 0.5f) * 0.7f);
            bright = true;
        }

        @Override
        public void tick() {
            was.set(turn);
            super.tick();
            if (onGround) return;
            xd = xd * 0.90 + 0.010 * Mth.sin(age * 0.22f + phase);
            zd = zd * 0.90 + 0.010 * Mth.cos(age * 0.19f + phase);
            yd = Math.max(yd * 0.90 - 0.012, -0.075);
            turn.mul(spin);
        }

        @Override
        public void render(VertexConsumer out, Camera cam, float pt) {
            flat(out, cam, pt, new Quaternionf(was).slerp(turn, pt), quadSize, 1 - Look.ease((age + pt - lifetime + 18) / 18));
        }
    }

    // ================================================================== explosions
    private static Particle boom(ClientLevel l, Vec3 at, float big, RandomSource r) {
        for (int i = Bits.count(26 * big, r); i > 0; i--) {
            Vec3 d = new Vec3(r.nextGaussian(), r.nextGaussian() * 0.8 + 0.25, r.nextGaussian()).normalize();
            Bits.add(new Billow(l, at.add(d.scale(0.5 * big)), d.scale((0.10 + 0.26 * r.nextDouble()) * (0.55 + 0.45 * big)), (0.65f + 0.75f * r.nextFloat()) * (0.45f + 0.55f * big), r));
        }
        for (int i = Bits.count(34 * big, r); i > 0; i--) {
            Vec3 d = new Vec3(r.nextGaussian(), Math.abs(r.nextGaussian()) + 0.2, r.nextGaussian()).normalize();
            Bits.add(new Cinder(l, at, d.scale((0.28 + 0.45 * r.nextDouble()) * (0.5 + 0.5 * big)), r));
        }
        Bits.add(new Bits.Ring(l, at, net.minecraft.core.Direction.UP, 0xFFE2B0, 0.4f, 5.2f * big, 9, 0.6f));
        return new Flash(l, at, 3.4f * big, r);
    }

    private static final class Flash extends Bits.Bit {
        private final float size;

        Flash(ClientLevel l, Vec3 at, float size, RandomSource r) {
            super(l, at.x, at.y, at.z, "flash", 0xFFF6DC);
            this.size = size;
            roll = r.nextFloat();
            lifetime = 5;
            bright = true;
        }

        @Override
        public void render(VertexConsumer out, Camera cam, float pt) {
            float u = Math.min(1, (age + pt) / lifetime);
            facing(out, cam, x, y, z, roll, size * (0.55f + 0.6f * Look.easeOut(u)), 1, 1 - u * u, 0xF000F0);
        }
    }

    /** One ball of smoke: glowing at first, then rolling out and turning grey. */
    private static final class Billow extends Bits.Bit {
        private static final int[] COLORS = { 0xFFF3C4, 0xFFB648, 0xE0662A, 0x6E4A44, 0x55525A, 0x77757C };
        private final float size, spin;

        Billow(ClientLevel l, Vec3 at, Vec3 v, float size, RandomSource r) {
            super(l, at.x, at.y, at.z, "boom_0", COLORS[0]);
            xd = v.x;
            yd = v.y;
            zd = v.z;
            this.size = size;
            friction = 0.84f;
            roll = r.nextInt(4) * Mth.HALF_PI;
            spin = (r.nextFloat() - 0.5f) * 0.05f;
            lifetime = 24 + r.nextInt(26);
        }

        @Override
        public void tick() {
            super.tick();
            yd += 0.0035;
            if (!removed) setSprite(Bits.sprite("boom_" + Math.min(7, age * 8 / lifetime)));
        }

        @Override
        public void render(VertexConsumer out, Camera cam, float pt) {
            float u = Math.min(0.999f, (age + pt) / lifetime), k = Math.min(0.999f, u * 1.35f) * (COLORS.length - 1);
            tint(Shades.mix(COLORS[(int) k], COLORS[(int) k + 1], k - (int) k));
            int light = getLightColor(pt), hot = (int) (240 * (1 - Look.ease(u / 0.35f)));
            facing(out, cam, Mth.lerp(pt, xo, x), Mth.lerp(pt, yo, y), Mth.lerp(pt, zo, z), roll + spin * (age + pt), size * (0.55f + 0.65f * Look.easeOut(u)), 1,
                    0.96f * (1 - Look.ease((u - 0.6f) / 0.4f)), Math.max(light & 0xFFFF, hot) | light & 0xFFFF0000);
        }
    }

    /** A glowing bit that arcs away, leaving a short streak. */
    private static final class Cinder extends Bits.Bit {
        Cinder(ClientLevel l, Vec3 at, Vec3 v, RandomSource r) {
            super(l, at.x, at.y, at.z, "hot", 0xFFE08A);
            xd = v.x;
            yd = v.y;
            zd = v.z;
            quadSize = 0.045f + 0.045f * r.nextFloat();
            lifetime = 14 + r.nextInt(22);
            friction = 0.95f;
            gravity = 0.75f;
            bright = true;
        }

        @Override
        public void render(VertexConsumer out, Camera cam, float pt) {
            float u = Math.min(1, (age + pt) / lifetime);
            double px = Mth.lerp(pt, xo, x), py = Mth.lerp(pt, yo, y), pz = Mth.lerp(pt, zo, z);
            for (int i = 0; i < 4; i++) {
                float w = 1 - i * 0.22f;
                tint(Shades.mix(i == 0 ? 0xFFF4C8 : 0xFFB040, 0xC03A10, Math.min(1, u + i * 0.18f)));
                facing(out, cam, px - xd * i * 0.45, py - yd * i * 0.45, pz - zd * i * 0.45, 0, quadSize * w * (1 - 0.5f * u), 1, (1 - Look.ease((u - 0.6f) / 0.4f)) * w, 0xF000F0);
            }
        }
    }
}
