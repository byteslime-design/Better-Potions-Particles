package com.slimebyte.potions;

import java.util.HashMap;
import java.util.List;
import java.util.Map;

import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.Holder;
import net.minecraft.core.component.DataComponents;
import net.minecraft.core.particles.ColorParticleOption;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.util.Mth;
import net.minecraft.util.RandomSource;
import net.minecraft.world.effect.MobEffect;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.entity.AreaEffectCloud;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.projectile.ThrowableItemProjectile;
import net.minecraft.world.entity.projectile.ThrownExperienceBottle;
import net.minecraft.world.entity.projectile.ThrownPotion;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.alchemy.PotionContents;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;

import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.ClientTickEvent;
import net.neoforged.neoforge.event.entity.EntityLeaveLevelEvent;
import net.neoforged.neoforge.event.tick.EntityTickEvent;

/** What happens when a bottle breaks, and the mist a lingering potion leaves behind. */
@EventBusSubscriber(modid = "better_potions_particles", value = Dist.CLIENT)
public final class Splash {

    private Splash() {}

    static final int WATER = 0x3F76E4;

    // ================================================================== what is in it
    /** The looks of everything in a potion, or plain water. */
    static List<Look> looks(PotionContents c) {
        List<Look> l = new java.util.ArrayList<>();
        for (MobEffectInstance e : c.getAllEffects()) l.add(look(e.getEffect()));
        return l.isEmpty() ? List.of(Look.WATER) : l;
    }

    static Look look(Holder<MobEffect> e) {
        return e.unwrapKey().filter(k -> k.location().getNamespace().equals("minecraft")).map(k -> Look.of(k.location().getPath())).orElse(Look.OTHER);
    }

    private static final Map<Integer, Look> BY_COLOR = new HashMap<>();

    /** The game only tells us the colour of the effects on others, but every effect has its own. */
    static Look byColor(int rgb) {
        if (BY_COLOR.isEmpty()) BuiltInRegistries.MOB_EFFECT.holders().forEach(h -> BY_COLOR.putIfAbsent(h.value().getColor() & 0xFFFFFF, look(h)));
        return BY_COLOR.getOrDefault(rgb & 0xFFFFFF, Look.OTHER);
    }

    // ================================================================== breaking
    /** The game's own splash swirls are left out while ours are flying. */
    static long quietUntil;

    @SubscribeEvent
    public static void onLeave(EntityLeaveLevelEvent e) {
        if (!(e.getLevel() instanceof ClientLevel level) || !(e.getEntity() instanceof ThrowableItemProjectile thrown)) return;
        if (!(thrown instanceof ThrownPotion) && !(thrown instanceof ThrownExperienceBottle)) return;
        Entity.RemovalReason why = thrown.getRemovalReason();
        Minecraft mc = Minecraft.getInstance();
        if (why == null || why == Entity.RemovalReason.UNLOADED_TO_CHUNK || why == Entity.RemovalReason.CHANGED_DIMENSION || mc.player == null || mc.player.distanceToSqr(thrown) > 48 * 48) return;

        // Here it keeps flying for a few ticks after the server says it broke, so it may already be inside the
        // ground. Step back along its path until it is out in the open, then look for the surface.
        Vec3 from = thrown.position(), v = thrown.getDeltaMovement();
        if (v.lengthSqr() < 1e-4) v = new Vec3(0, -0.3, 0);
        Vec3 open = from;
        for (int i = 0; i < 12 && buried(level, open); i++) open = open.subtract(v.scale(0.5));
        if (buried(level, open)) return;
        BlockHitResult hit = clip(level, thrown, open, from.add(v.scale(1.6)));
        boolean onMob = false;
        if (hit.getType() != HitResult.Type.BLOCK) {                 // it broke on a mob: the rest runs down to the floor
            hit = clip(level, thrown, open, open.add(0, -5, 0));
            onMob = hit.getType() != HitResult.Type.BLOCK || hit.getLocation().distanceTo(open) > 0.6;
        }
        Vec3 at = hit.getType() == HitResult.Type.BLOCK ? hit.getLocation() : null;
        Direction face = at != null ? hit.getDirection() : Direction.UP;

        ItemStack s = thrown.getItem();
        PotionContents c = s.getOrDefault(DataComponents.POTION_CONTENTS, PotionContents.EMPTY);
        boolean xp = thrown instanceof ThrownExperienceBottle;
        shatter(level, onMob || at == null ? open : at, at, face, xp ? 0xB8E83A : c.hasEffects() ? c.getColor() & 0xFFFFFF : WATER,
                xp ? List.of(Look.HERO_OF_THE_VILLAGE) : looks(c), s.is(Items.LINGERING_POTION), v, force(thrown.getId(), v));
        quietUntil = level.getGameTime() + 3;
    }

    // ------------------------------------------------------------------ how hard was it thrown
    private static final Map<Integer, Float> THROWN = new HashMap<>();

    /** Remembers the way a bottle left the hand: how far below the horizon the thrower was looking, in degrees. */
    private static void remember(Entity e) {
        if (THROWN.containsKey(e.getId())) return;
        if (THROWN.size() > 200) THROWN.clear();
        Vec3 v = e.getDeltaMovement();
        double l = v.length();
        // the game tosses bottles 20 degrees above where you look
        if (l > 0.01) THROWN.put(e.getId(), (float) Math.toDegrees(Math.asin(-v.y / l)) + 20);
    }

    /** 0 for a lob or a level throw, 1 for one hurled at the ground, or one that had a very long way to fall. */
    private static float force(int id, Vec3 v) {
        Float down = THROWN.remove(id);
        float thrown = down == null ? 0.5f : (down - 4) / 30, fell = (float) (v.length() - 0.95) / 0.45f;
        return Mth.clamp(Math.max(thrown, fell), 0, 1);
    }

    private static void shatter(ClientLevel level, Vec3 burst, Vec3 floor, Direction face, int color, List<Look> looks, boolean lingering, Vec3 v, float force) {
        RandomSource r = level.random;
        Vec3 n = new Vec3(face.getStepX(), face.getStepY(), face.getStepZ()), out = burst.add(n.scale(0.10));
        if (PotionsConfig.on(PotionsConfig.SHARDS)) {
            for (int i = Bits.count(Mth.lerp(force, 13, 26), r); i > 0; i--)             // mostly clear glass, some still wet
                Bits.add(new Bits.Shard(level, burst, face, i % 3 == 0 ? Shades.mix(0xE8F6FF, color, 0.65f) : 0xE8F6FF, 0.05f + r.nextFloat() * 0.055f, Mth.lerp(force, 0.62f, 1.25f), r));
        }
        if (floor != null && PotionsConfig.on(PotionsConfig.PUDDLES)) Bits.add(new Bits.Puddle(level, floor, face, color, (lingering ? 0.86f : 0.70f) + 0.28f * force, force, r));
        if (PotionsConfig.on(PotionsConfig.DROPS)) {
            Bits.add(new Bits.Ring(level, burst, face, Shades.mix(color, 0xFFFFFF, 0.35f), 0.15f, Mth.lerp(force, 0.9f, 1.9f), force > 0.6f ? 8 : 12, Mth.lerp(force, 0.45f, 0.85f)));
            Vec3 slide = v.subtract(n.scale(v.dot(n))).scale(0.22);  // what is left of the throw, along the surface
            for (int i = Bits.count(Mth.lerp(force, 12, 44), r); i > 0; i--) {
                double a = r.nextDouble() * Mth.TWO_PI, k = (0.05 + 0.17 * Math.sqrt(r.nextDouble())) * Mth.lerp(force, 0.55, 1.35);
                Vec3 side = around(face, a).scale(k), go = side.add(n.scale((0.10 + 0.24 * r.nextDouble()) * Mth.lerp(force, 0.65, 1.15))).add(slide);
                Bits.add(new Bits.Drop(level, out, face == Direction.DOWN ? go : go.add(0, 0.05, 0), color, 0.028f + r.nextFloat() * 0.034f, i % 2 == 0, r));
            }
            for (int i = Bits.count(9, r); i > 0; i--) {
                Vec3 side = around(face, r.nextDouble() * Mth.TWO_PI);
                Bits.add(new Bits.Mist(level, out.add(side.scale(0.2)), side.scale(0.05 + 0.05 * r.nextDouble()).add(n.scale(0.02)), color, 0.45f + r.nextFloat() * 0.3f, 22 + r.nextInt(14), 0.55f, r));
            }
        }
        if (PotionsConfig.on(PotionsConfig.EFFECTS)) {
            int each = Math.max(5, 20 / looks.size());
            for (Look l : looks) for (int i = Bits.count(each, r); i > 0; i--) {
                Vec3 p = out.add(around(face, r.nextDouble() * Mth.TWO_PI).scale(1.3 * Math.sqrt(r.nextDouble())));
                Bits.add(new Bits.Sign(level, l, p, 0.35f, 0.9f, color, 1.05f, r));
            }
        }
    }

    /** A direction lying in the surface. */
    private static Vec3 around(Direction face, double a) {
        double c = Math.cos(a), s = Math.sin(a);
        return switch (face.getAxis()) {
            case X -> new Vec3(0, c, s);
            case Y -> new Vec3(c, 0, s);
            case Z -> new Vec3(c, s, 0);
        };
    }

    private static boolean buried(ClientLevel level, Vec3 p) {
        BlockPos at = BlockPos.containing(p);
        for (AABB box : level.getBlockState(at).getCollisionShape(level, at).toAabbs()) if (box.move(at).contains(p)) return true;
        return false;
    }

    private static BlockHitResult clip(ClientLevel level, Entity thrown, Vec3 from, Vec3 to) {
        return level.clip(new ClipContext(from, to, ClipContext.Block.COLLIDER, ClipContext.Fluid.NONE, thrown));
    }

    // ================================================================== flying and lingering
    @SubscribeEvent
    public static void onEntityTick(EntityTickEvent.Pre e) {
        if (!(e.getEntity().level() instanceof ClientLevel level)) return;
        if (e.getEntity() instanceof AreaEffectCloud cloud && PotionsConfig.on(PotionsConfig.CLOUDS)) {
            e.setCanceled(true);                                    // on our side its tick only makes the old swirls
            mist(level, cloud);
        } else if (e.getEntity() instanceof ThrowableItemProjectile t && (t instanceof ThrownPotion || t instanceof ThrownExperienceBottle)) {
            remember(t);
            if (!(t instanceof ThrownPotion p) || p.tickCount <= 1 || !PotionsConfig.on(PotionsConfig.DROPS)) return;
            PotionContents c = p.getItem().getOrDefault(DataComponents.POTION_CONTENTS, PotionContents.EMPTY);
            if (Bits.count(0.55f, level.random) > 0) Bits.add(new Bits.Drop(level, p.position().add(0, 0.1, 0), p.getDeltaMovement().scale(0.35), c.hasEffects() ? c.getColor() & 0xFFFFFF : WATER, 0.028f, false, level.random));
        }
    }

    /** A blanket of mist that rolls slowly round its middle and shows exactly how far the potion reaches. */
    private static void mist(ClientLevel level, AreaEffectCloud c) {
        RandomSource r = level.random;
        float size = c.getRadius();
        boolean waiting = c.isWaiting(), dragon = !(c.getParticle() instanceof ColorParticleOption) && c.getParticle().getType() == ParticleTypes.DRAGON_BREATH;
        int color = c.getParticle() instanceof ColorParticleOption o ? (int) (o.getRed() * 255) << 16 | (int) (o.getGreen() * 255) << 8 | (int) (o.getBlue() * 255) : dragon ? 0xC455E0 : 0xD8D8E0;
        Look look = dragon ? Look.BAD_OMEN : byColor(color);
        if (waiting) size = Math.min(size, 0.6f);
        for (int i = Bits.count(Math.min(9, 0.45f + 0.62f * size), r); i > 0; i--) {
            double a = r.nextDouble() * Mth.TWO_PI, d = Math.sqrt(r.nextDouble()) * size;
            Vec3 p = new Vec3(c.getX() + Math.cos(a) * d, c.getY() + 0.10 + 0.22 * r.nextDouble(), c.getZ() + Math.sin(a) * d);
            Vec3 turn = new Vec3(-Math.sin(a), 0, Math.cos(a)).scale(0.018 + 0.010 * d).add(Math.cos(a) * 0.006, 0.002, Math.sin(a) * 0.006);
            Bits.add(new Bits.Mist(level, p, turn, color, 0.50f + r.nextFloat() * 0.45f, 26 + r.nextInt(18), 0.42f, r));
        }
        if (!waiting && c.tickCount % 24 == 0) Bits.add(new Bits.Ring(level, c.position(), Direction.UP, Shades.mix(color, 0xFFFFFF, 0.3f), size * 0.55f, size * 1.05f, 30, 0.34f));
        if (!waiting && look != Look.OTHER) for (int i = Bits.count(0.10f * size, r); i > 0; i--) {
            double a = r.nextDouble() * Mth.TWO_PI, d = Math.sqrt(r.nextDouble()) * size;
            Bits.add(new Bits.Sign(level, look, c.position().add(Math.cos(a) * d, 0, Math.sin(a) * d), 0.3f, 0.8f, color, 0.95f, r));
        }
    }

    // ================================================================== housekeeping
    private static ClientLevel last;

    @SubscribeEvent
    public static void onClientTick(ClientTickEvent.Post e) {
        ClientLevel level = Minecraft.getInstance().level;
        if (level != last) {
            Bits.Kept.forgetAll();
            last = level;
        } else if (level != null && level.getGameTime() % 40 == 0) Bits.Kept.forgetGone();
    }
}
