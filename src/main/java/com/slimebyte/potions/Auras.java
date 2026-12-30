package com.slimebyte.potions;

import java.util.HashMap;
import java.util.List;
import java.util.Map;

import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.particle.BreakingItemParticle;
import net.minecraft.client.particle.Particle;
import net.minecraft.client.particle.ParticleProvider;
import net.minecraft.client.particle.SpellParticle;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.core.Direction;
import net.minecraft.core.Holder;
import net.minecraft.core.particles.ColorParticleOption;
import net.minecraft.core.particles.ItemParticleOption;
import net.minecraft.core.particles.ParticleOptions;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.core.particles.SimpleParticleType;
import net.minecraft.util.RandomSource;
import net.minecraft.world.effect.MobEffect;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.projectile.ThrownPotion;
import net.minecraft.world.item.Items;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;

import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.ClientTickEvent;
import net.neoforged.neoforge.client.event.RegisterParticleProvidersEvent;

/** Swaps the game's one swirl for a picture and a motion per effect, on everyone who has one. */
public final class Auras {

    private Auras() {}

    @EventBusSubscriber(modid = "better_potions_particles", bus = EventBusSubscriber.Bus.MOD, value = Dist.CLIENT)
    public static final class Setup {
        @SubscribeEvent
        public static void onProviders(RegisterParticleProvidersEvent e) {
            e.registerSpriteSet(ParticleTypes.ENTITY_EFFECT, set -> new Effect(new SpellParticle.MobEffectProvider(set)));
            e.registerSpriteSet(ParticleTypes.EFFECT, set -> new Burst(new SpellParticle.Provider(set)));
            e.registerSpriteSet(ParticleTypes.INSTANT_EFFECT, set -> new Burst(new SpellParticle.InstantProvider(set)));
            e.registerSpriteSet(ParticleTypes.INFESTED, set -> new Named(Look.INFESTED, new SpellParticle.Provider(set)));
            e.registerSpriteSet(ParticleTypes.RAID_OMEN, set -> new Named(Look.RAID_OMEN, new SpellParticle.Provider(set)));
            e.registerSpriteSet(ParticleTypes.TRIAL_OMEN, set -> new Named(Look.TRIAL_OMEN, new SpellParticle.Provider(set)));
            e.registerSpriteSet(ParticleTypes.WITCH, set -> new Named(Look.NAUSEA, new SpellParticle.WitchProvider(set)));
            BreakingItemParticle.Provider crumbs = new BreakingItemParticle.Provider();
            e.registerSpecial(ParticleTypes.ITEM, (ItemParticleOption o, ClientLevel l, double x, double y, double z, double a, double b, double c) ->
                    o.getItem().is(Items.SPLASH_POTION) && PotionsConfig.on(PotionsConfig.SHARDS) ? null : crumbs.createParticle(o, l, x, y, z, a, b, c));
        }
    }

    private static boolean on() {
        return PotionsConfig.on(PotionsConfig.EFFECTS);
    }

    /** Whoever this particle was meant for: the creature it appeared inside. */
    private static LivingEntity body(ClientLevel l, double x, double y, double z) {
        LivingEntity best = null;
        double near = 9;
        for (LivingEntity e : l.getEntitiesOfClass(LivingEntity.class, new AABB(x - 0.4, y - 0.4, z - 0.4, x + 0.4, y + 0.4, z + 0.4))) {
            double d = e.getBoundingBox().getCenter().distanceToSqr(x, y, z);
            if (d < near) {
                near = d;
                best = e;
            }
        }
        return best;
    }

    private static Particle sign(ClientLevel l, Look look, int color, double x, double y, double z) {
        Minecraft mc = Minecraft.getInstance();
        LivingEntity e = body(l, x, y, z);
        RandomSource r = l.random;
        if (Bits.count(1, r) == 0) return null;
        if (e == null) return new Bits.Sign(l, look, new Vec3(x, y - 0.3, z), 0.3f, 0.6f, color, 0.9f, r);
        // not right in front of your own eyes; the screen edges show it instead
        if (e == mc.getCameraEntity() && mc.options.getCameraType().isFirstPerson() && r.nextFloat() < 0.6f) return null;
        return new Bits.Sign(l, look, e, color, (float) Math.min(1.6, 0.75 + 0.25 * e.getBbWidth() / 0.6), r);
    }

    private record Effect(ParticleProvider<ColorParticleOption> old) implements ParticleProvider<ColorParticleOption> {
        @Override
        public Particle createParticle(ColorParticleOption o, ClientLevel l, double x, double y, double z, double a, double b, double c) {
            if (!on()) return old.createParticle(o, l, x, y, z, a, b, c);
            int color = Math.round(o.getRed() * 255) << 16 | Math.round(o.getGreen() * 255) << 8 | Math.round(o.getBlue() * 255);
            return sign(l, Splash.byColor(color), color, x, y, z);
        }
    }

    private record Named(Look look, ParticleProvider<SimpleParticleType> old) implements ParticleProvider<SimpleParticleType> {
        @Override
        public Particle createParticle(SimpleParticleType o, ClientLevel l, double x, double y, double z, double a, double b, double c) {
            return on() ? sign(l, look, 0xFFFFFF, x, y, z) : old.createParticle(o, l, x, y, z, a, b, c);
        }
    }

    /** The cloud of swirls the game adds to a breaking potion. Ours take its place. */
    private record Burst(ParticleProvider<SimpleParticleType> old) implements ParticleProvider<SimpleParticleType> {
        private static long asked = -1;
        private static boolean ours;

        @Override
        public Particle createParticle(SimpleParticleType o, ClientLevel l, double x, double y, double z, double a, double b, double c) {
            if (on()) {
                if (asked != l.getGameTime()) {
                    asked = l.getGameTime();
                    ours = l.getGameTime() <= Splash.quietUntil || !l.getEntitiesOfClass(ThrownPotion.class, new AABB(x - 3, y - 3, z - 3, x + 3, y + 3, z + 3)).isEmpty();
                }
                if (ours) return null;
            }
            return old.createParticle(o, l, x, y, z, a, b, c);
        }
    }

    // ================================================================== your own effects starting and ending
    /** When each of your effects began, in game time, for the edges of the screen. */
    static final Map<Holder<MobEffect>, Long> SINCE = new HashMap<>();
    private static LocalPlayer who;

    @EventBusSubscriber(modid = "better_potions_particles", value = Dist.CLIENT)
    public static final class Ticks {
        @SubscribeEvent
        public static void onClientTick(ClientTickEvent.Post e) {
            Minecraft mc = Minecraft.getInstance();
            LocalPlayer p = mc.player;
            if (p == null || mc.level == null) {
                SINCE.clear();
                who = null;
                return;
            }
            boolean fresh = p != who;                               // just joined: what you already have is old news
            if (fresh) SINCE.clear();
            who = p;
            long now = mc.level.getGameTime();
            for (MobEffectInstance i : p.getActiveEffects()) {
                if (SINCE.containsKey(i.getEffect())) continue;
                SINCE.put(i.getEffect(), fresh ? now - 200 : now);
                if (!fresh && on() && i.isVisible()) begin(mc.level, p, Splash.look(i.getEffect()), i.getEffect().value().getColor() & 0xFFFFFF);
            }
            for (Holder<MobEffect> h : List.copyOf(SINCE.keySet())) if (!p.hasEffect(h)) SINCE.remove(h);
        }
    }

    private static void begin(ClientLevel l, LocalPlayer p, Look look, int color) {
        RandomSource r = l.random;
        boolean first = Minecraft.getInstance().options.getCameraType().isFirstPerson();
        Bits.add(new Bits.Ring(l, p.position().add(0, 0.04, 0), Direction.UP, Shades.mix(color, 0xFFFFFF, 0.3f), 0.3f, 1.7f, 12, 0.8f));
        for (int i = Bits.count(first ? 7 : 16, r); i > 0; i--) Bits.add(new Bits.Sign(l, look, p, color, 1.05f, r));
    }
}
