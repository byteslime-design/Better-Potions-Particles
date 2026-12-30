package com.slimebyte.potions;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.math.Axis;

import net.minecraft.client.Minecraft;
import net.minecraft.client.model.HumanoidModel;
import net.minecraft.client.model.PlayerModel;
import net.minecraft.client.model.geom.ModelPart;
import net.minecraft.util.Mth;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.HumanoidArm;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.UseAnim;

import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.fml.common.asm.enumextension.EnumProxy;
import net.neoforged.neoforge.client.IArmPoseTransformer;
import net.neoforged.neoforge.client.event.ClientTickEvent;
import net.neoforged.neoforge.client.event.RenderPlayerEvent;

import org.joml.Matrix4f;
import org.joml.Quaternionf;
import org.joml.Vector3f;

import java.util.HashMap;
import java.util.Map;

/**
 * Drinking, seen from outside. The bottle goes to the lips, the head tips back a little further with every gulp, and
 * both come down again at the end.
 *
 * The bottle follows the mouth and the arm follows the bottle, so the three always meet, wherever the player looks.
 */
@EventBusSubscriber(modid = "better_potions_particles", value = Dist.CLIENT)
public final class Chug {

    private Chug() {}

    /** The extra arm pose, added to the game's own list by META-INF/enumextensions.json. */
    public static final EnumProxy<HumanoidModel.ArmPose> POSE = new EnumProxy<>(HumanoidModel.ArmPose.class, false, (IArmPoseTransformer) Chug::pose);

    /** Where one player is in it: up counts 0 to 1 while the bottle rises, and back again. */
    private static final class State {
        float up, upBefore, ticks, ticksBefore, full = 32, tip, tipBefore, refill = 1, refillBefore = 1;
        HumanoidArm arm = HumanoidArm.RIGHT;
        boolean drank;
    }

    private static final Map<Integer, State> STATES = new HashMap<>();

    // what is being drawn right now
    private static State now;
    private static int id;
    private static float part, weight;
    private static float armX, armY, headX, headY;                  // arm and head once the bottle is at the lips
    private static PlayerModel<?> model;
    private static HumanoidModel.ArmPose usual = HumanoidModel.ArmPose.ITEM;

    @SubscribeEvent
    public static void onTick(ClientTickEvent.Post e) {
        Minecraft mc = Minecraft.getInstance();
        if (mc.level == null) {
            STATES.clear();
            return;
        }
        if (mc.isPaused()) return;
        for (Player p : mc.level.players()) {
            boolean drinks = p.isUsingItem() && p.getUseItem().getUseAnimation() == UseAnim.DRINK && Bottles.KINDS.containsKey(p.getUseItem().getItem());
            State s = drinks ? STATES.computeIfAbsent(p.getId(), k -> new State()) : STATES.get(p.getId());
            if (s == null) continue;
            s.upBefore = s.up;
            s.ticksBefore = s.ticks;
            s.refillBefore = s.refill;
            s.tipBefore = s.tip;
            if (drinks) {
                float t = p.getTicksUsingItem();
                if (t <= 1 || t < s.ticks) s.ticksBefore = t - 1;
                s.ticks = t;
                s.full = Math.max(8, p.getUseItem().getUseDuration(p));
                s.arm = p.getUsedItemHand() == InteractionHand.MAIN_HAND ? p.getMainArm() : p.getMainArm().getOpposite();
                s.up = Math.min(1, s.up + 1 / 7f);
                s.drank = t >= s.full - 3;
                s.refill = s.drank ? 0 : Math.min(1, s.refill + 1 / 9f);
                s.tip += Mth.clamp((t - 5) / (s.full - 9) - s.tip, -1 / 8f, 1 / 8f);      // starting the next one straight away: ease back first
                s.tip = Mth.clamp(s.tip, 0, 1);
            } else {
                s.up = Math.max(0, s.up - 1 / 9f);
                s.refill = Math.min(1, s.refill + 1 / 9f);
                if (s.up == 0 && s.upBefore == 0 && s.refillBefore == 1) STATES.remove(p.getId());
            }
        }
        STATES.keySet().removeIf(k -> mc.level.getEntity(k) == null);
    }

    /** How full the bottle in somebody's hand is just after they emptied one: a fresh one fills up instead of popping in. */
    static float refill(LivingEntity e, float pt) {
        State s = e == null ? null : STATES.get(e.getId());
        return s == null ? 1 : Look.ease(Mth.lerp(pt, s.refillBefore, s.refill));
    }

    /** Still open: the cork stays off until the bottle is back down. */
    static boolean open(LivingEntity e) {
        State s = e == null ? null : STATES.get(e.getId());
        return s != null && s.up > 0.15f;
    }

    // ================================================================== drawing a player
    @SubscribeEvent
    public static void onPlayer(RenderPlayerEvent.Pre e) {
        now = null;
        State s = STATES.get(e.getEntity().getId());
        if (s == null || !PotionsConfig.on(PotionsConfig.HANDS)) return;
        PlayerModel<?> m = e.getRenderer().getModel();
        part = e.getPartialTick();
        weight = Look.ease(Mth.lerp(part, s.upBefore, s.up)) * (1 - Mth.clamp(e.getEntity().getSwimAmount(part), 0, 1));
        if (weight < 0.001f || e.getEntity().isFallFlying() || e.getEntity().isSleeping()) return;
        HumanoidModel.ArmPose chug = extra();
        if (chug == null) return;
        now = s;
        id = e.getEntity().getId();
        model = m;
        if (s.arm == HumanoidArm.RIGHT) {
            usual = m.rightArmPose;
            m.rightArmPose = chug;
        } else {
            usual = m.leftArmPose;
            m.leftArmPose = chug;
        }
    }

    private static boolean missing;

    private static HumanoidModel.ArmPose extra() {
        if (missing) return null;
        try {
            return POSE.getValue();
        } catch (RuntimeException | LinkageError x) {                // the list entry did not load: keep the game's own arm
            missing = true;
            return null;
        }
    }

    @SubscribeEvent
    public static void onPlayerDone(RenderPlayerEvent.Post e) {
        now = null;
    }

    private static float tip() {
        return Look.ease(Mth.lerp(part, now.tipBefore, now.tip));
    }

    /** A small dip five times on the way down. */
    private static float gulp() {
        float k = (Mth.lerp(part, now.ticksBefore, now.ticks) - 5) / (now.full - 8);
        return k <= 0 || k >= 1 ? 0 : Look.hump(Look.frac(k * 5), 0.35f, 0.95f);
    }

    private static final float RAD = Mth.DEG_TO_RAD, RIM = 4.9f * 0.55f, BELLY = 2.5f * 0.55f;   // rim above, belly below the middle, in pixels

    /** The way out of the mouth to the bottle's bottom, as the head sees it: a bit downhill first, uphill at the end. */
    private static Vector3f out() {
        float a = (-24 + 42 * tip() + 2.5f * gulp()) * RAD;
        return new Vector3f(0, -Mth.sin(a), -Mth.cos(a));
    }

    private static Vector3f lips() {
        return new Vector3f(0, -1.7f, -4.62f);
    }

    /** Called by the game while it poses the body. */
    private static void pose(HumanoidModel<?> m, LivingEntity e, HumanoidArm arm) {
        boolean right = arm == HumanoidArm.RIGHT;
        ModelPart part = right ? m.rightArm : m.leftArm;
        part.yRot = 0;
        if (usual != HumanoidModel.ArmPose.EMPTY) part.xRot = part.xRot * 0.5f - Mth.PI / 10;
        if (now == null || e.getId() != id || arm != now.arm) return;
        float w = weight, side = right ? 1 : -1;

        // the head: mostly ahead, tipping back
        headY = m.head.yRot * 0.35f;
        headX = Mth.clamp(m.head.xRot, -0.6f, 0.6f) * 0.25f - (4 + 32 * tip() + 3 * gulp()) * RAD;
        m.head.yRot = Mth.lerp(w, m.head.yRot, headY);
        m.head.xRot = Mth.lerp(w, m.head.xRot, headX);

        // the arm: along the bottle's outer side, hand on its belly
        float neck = m.crouching ? 4.2f : 0, shoulder = m.crouching ? 5.2f : 2;
        Quaternionf head = new Quaternionf().rotationZYX(0, headY, headX);
        Vector3f belly = out().mul(RIM + BELLY).add(lips()).rotate(head).add(0, neck, 0).sub(-5 * side, shoulder, 0);
        Vector3f way = new Vector3f(belly).normalize(), beside = new Vector3f(-side, 0.75f, 0.1f);
        beside.sub(new Vector3f(way).mul(way.dot(beside))).normalize();
        Vector3f to = belly.add(beside.mul(3.7f)).normalize();
        float x = armX = -(float) Math.acos(Mth.clamp(to.y, -1, 1)), y = armY = (float) Mth.atan2(-to.x, -to.z);

        float age = e.tickCount + Chug.part, f = right ? 1 : -1;           // take out what the game adds afterwards
        x -= f * Mth.sin(age * 0.067f) * 0.05f + (m.crouching ? 0.4f : 0);
        float z = -f * (Mth.cos(age * 0.09f) * 0.05f + 0.05f);
        part.xRot = Mth.lerp(w, part.xRot, x);
        part.yRot = Mth.lerp(w, 0, y);
        part.zRot = Mth.lerp(w, part.zRot, z);
    }

    /**
     * Moves the bottle from the hand to the lips. ps is where the hand is, plain the way the bottle normally sits in it.
     * Returns false if this is not the bottle somebody is drinking from.
     */
    static boolean hold(LivingEntity e, boolean left, PoseStack ps, Matrix4f plain) {
        if (now == null || e == null || e.getId() != id || left != (now.arm == HumanoidArm.LEFT)) return false;
        // where the bottle sits in the hand when it is at the lips; from the first moment on it slides towards that place,
        // so it never leaves the hand
        ModelPart a = left ? model.leftArm : model.rightArm, h = model.head;
        float ax = a.xRot, ay = a.yRot, az = a.zRot, hx = h.xRot, hy = h.yRot;
        a.setRotation(armX, armY, 0);
        h.setRotation(headX, headY, 0);
        PoseStack hand = new PoseStack(), head = new PoseStack();
        model.translateToHand(now.arm, hand);
        h.translateAndRotate(head);
        a.setRotation(ax, ay, az);
        h.setRotation(hx, hy, 0);
        hand.mulPose(Axis.XP.rotationDegrees(-90));
        hand.mulPose(Axis.YP.rotationDegrees(180));
        hand.translate((left ? -1 : 1) / 16f, 0.125f, -0.625f);

        Vector3f out = out(), at = new Vector3f(out).mul(RIM).add(lips()).div(16);
        Vector3f y = new Vector3f(out).negate(), x = new Vector3f(-1, 0, 0), z = new Vector3f(x).cross(y);
        Matrix4f there = new Matrix4f(hand.last().pose()).invert().mul(head.last().pose()).translate(at).mul(new Matrix4f(
                x.x, x.y, x.z, 0, y.x, y.y, y.z, 0, z.x, z.y, z.z, 0, 0, 0, 0, 1)).scale(plain.getScale(new Vector3f()));

        Vector3f from = plain.getTranslation(new Vector3f()), to = there.getTranslation(new Vector3f()), size = plain.getScale(new Vector3f());
        Quaternionf t0 = plain.getNormalizedRotation(new Quaternionf()), t1 = there.getNormalizedRotation(new Quaternionf()), turn = new Quaternionf(t0).slerp(t1, weight);
        // round the hand, never through it: keep the belly's distance from the arm
        float ax0 = (left ? 1 : -1) / 16f, ay0 = -0.125f, r0 = off(from, t0, ax0, ay0).length(), r1 = off(to, t1, ax0, ay0).length();
        from.lerp(to, weight);
        Vector3f away = off(from, turn, ax0, ay0);
        float is = away.length(), be = Mth.lerp(weight, r0, r1);
        if (is > 0.02f && is < be) from.add(away.mul(be / is - 1));
        ps.mulPose(new Matrix4f().translationRotateScale(from, turn, size));
        return true;
    }

    /** From the arm's middle line to the bottle's belly, straight across. */
    private static Vector3f off(Vector3f middle, Quaternionf turn, float x, float y) {
        Vector3f b = new Vector3f(0, -BELLY / 16, 0).rotate(turn).add(middle);
        return b.set(b.x - x, b.y - y, 0);
    }
}
