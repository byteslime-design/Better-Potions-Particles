package com.slimebyte.potions;

import com.mojang.blaze3d.platform.InputConstants;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.math.Axis;

import net.minecraft.client.KeyMapping;
import net.minecraft.client.Minecraft;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.util.Mth;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.HumanoidArm;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemDisplayContext;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.phys.Vec3;

import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.EventPriority;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.ClientTickEvent;
import net.neoforged.neoforge.client.event.RenderHandEvent;

/**
 * How a bottle moves in your hand: a twist as you take it out, a lazy sway, tipping back further with every gulp, a
 * proper wind-up for throwing. Hold Ctrl + Shift and nothing else to swirl it and watch the liquid go round.
 */
@EventBusSubscriber(modid = "better_potions_particles", value = Dist.CLIENT)
public final class Hands {

    private Hands() {}

    private static final class State {
        Item item = Items.AIR;
        float shown = -99, last = Float.NaN, swirl, drink, tip, yaw, pitch, lagX, lagY, speedX, speedY;
    }

    private static final State[] HAND = { new State(), new State() };
    private static boolean swirling;

    @SubscribeEvent(priority = EventPriority.LOW)
    public static void onHand(RenderHandEvent e) {
        Minecraft mc = Minecraft.getInstance();
        LocalPlayer p = mc.player;
        ItemStack s = e.getItemStack();
        int h = e.getHand() == InteractionHand.MAIN_HAND ? 0 : 1;
        State st = HAND[h];
        if (p == null || !Bottles.KINDS.containsKey(s.getItem()) || !PotionsConfig.on(PotionsConfig.HANDS)) {
            st.item = s.getItem();
            st.last = Float.NaN;
            return;
        }
        float pt = e.getPartialTick(), now = p.tickCount + pt, dt = Float.isNaN(st.last) ? 0 : Mth.clamp(now - st.last, 0, 3);
        st.last = now;
        if (st.item != s.getItem()) {
            st.item = s.getItem();
            st.shown = now;
            st.drink = st.swirl = st.tip = 0;
        }
        HumanoidArm arm = h == 0 ? p.getMainArm() : p.getMainArm().getOpposite();
        float side = arm == HumanoidArm.RIGHT ? 1 : -1;
        boolean using = p.isUsingItem() && p.getUsedItemHand() == e.getHand() && p.getUseItemRemainingTicks() > 0;
        st.drink += ((using ? 1 : 0) - st.drink) * step(using ? 0.34f : 0.26f, dt);
        st.swirl += ((h == 0 && swirling && !using ? 1 : 0) - st.swirl) * step(0.20f, dt);

        // the bottle trails a little behind when you look around
        float yaw = p.getViewYRot(pt), pitch = p.getViewXRot(pt);
        if (dt > 0) {
            float tx = Mth.clamp(Mth.wrapDegrees(yaw - st.yaw) / dt * 0.32f, -9, 9), ty = Mth.clamp((pitch - st.pitch) / dt * 0.32f, -9, 9);
            for (int i = 0; i < 4; i++) {
                float q = dt / 4;
                st.speedX += ((tx - st.lagX) * 0.16f - st.speedX * 0.52f) * q;
                st.speedY += ((ty - st.lagY) * 0.16f - st.speedY * 0.52f) * q;
                st.lagX += st.speedX * q;
                st.lagY += st.speedY * q;
            }
        }
        st.yaw = yaw;
        st.pitch = pitch;

        // ---- everything in pixels and degrees, for the right hand
        float in = 0, up = 0, near = 0, rx = 0, ry = 0, rz = 0;
        float t = now * 0.05f;
        up += 0.14f * Mth.sin(t * 1.7f);
        rz += 1.3f * Mth.sin(t * 1.1f + 1);
        rx += 0.9f * Mth.sin(t * 1.4f);
        in += st.lagX * 0.10f * side;
        ry += st.lagX * 0.9f * side;
        rz += st.lagX * 0.7f * side;
        up += st.lagY * 0.10f;
        rx += st.lagY * 0.8f;

        float d = (now - st.shown) / 9;                              // taking it out: up with a twist, a bit too far, settle
        if (d < 1) {
            float k = 1 - Look.easeOut(d), over = Mth.sin(d * 3.14f) * (1 - d);
            up += -7 * k + 1.1f * over;
            rz += -38 * k + 9 * over;
            ry += 30 * k;
        }
        float sw = e.getSwingProgress();
        if (sw > 0) {                                               // wind up, let fly
            float back = Look.hump(sw, 0.22f, 0.42f), go = Look.hump(sw - 0.18f, 0.24f, 0.82f);
            near += 3.2f * back - 6.5f * go;
            up += 2.2f * back + 1.4f * go;
            in += 1.6f * go;
            rx += 26 * back - 62 * go;
            rz += -10 * back;
        }
        if (st.swirl > 0.002f) {
            float w = st.swirl, a = now * 0.52f;
            in += (4.6f + 1.15f * Mth.cos(a)) * w;
            up += (2.6f + 0.35f * Mth.sin(a * 2)) * w;
            near += (1.6f + 1.15f * Mth.sin(a)) * w;
            rx += (4 + 7 * Mth.sin(a)) * w;
            rz += (-7 * Mth.cos(a)) * w;
        }
        if (st.drink > 0.002f) {
            float w = st.drink, ticks = using ? p.getTicksUsingItem() + pt : 40, full = Math.max(8, s.getUseDuration(p) - 3);
            st.tip += Mth.clamp((using ? Mth.clamp(ticks / full, 0, 1) : st.tip) - st.tip, -0.13f * dt, 0.13f * dt);      // the next bottle straight after: ease back first
            float tip = Look.ease(st.tip), gulp = Look.hump(Look.frac(Math.max(0, ticks - 5) / (full - 5) * 5), 0.35f, 0.95f);
            in += (6.8f) * w;
            up += (2.4f + 2.5f * tip + 0.45f * gulp) * w;
            near += (0.6f + 1.2f * tip + 0.5f * gulp) * w;
            rx += (14 + 56 * tip + 4 * gulp) * w;
            ry += 12 * w;
            rz += (4 + 1.5f * Mth.sin(ticks * 0.4f)) * w;
        }

        else st.tip = 0;

        PoseStack ps = e.getPoseStack();
        ps.pushPose();
        float equip = using ? 0 : e.getEquipProgress() * (sw > 0 ? 0.25f : 1);
        ps.translate((0.56f - in / 16) * side, -0.52f - equip * 0.6f + up / 16, -0.72f + near / 16);
        ps.mulPose(Axis.YP.rotationDegrees(ry * side));
        ps.mulPose(Axis.XP.rotationDegrees(rx));
        ps.mulPose(Axis.ZP.rotationDegrees(rz * side));
        mc.gameRenderer.itemInHandRenderer.renderItem(p, s, side > 0 ? ItemDisplayContext.FIRST_PERSON_RIGHT_HAND : ItemDisplayContext.FIRST_PERSON_LEFT_HAND,
                side < 0, ps, e.getMultiBufferSource(), e.getPackedLight());
        ps.popPose();
        e.setCanceled(true);
    }

    private static float step(float rate, float dt) {
        return 1 - (float) Math.exp(-rate * dt);
    }

    // ================================================================== swirling and corks
    private static boolean combo(Minecraft mc) {
        long w = mc.getWindow().getWindow();
        boolean ctrl = InputConstants.isKeyDown(w, 341) || InputConstants.isKeyDown(w, 345), shift = InputConstants.isKeyDown(w, 340) || InputConstants.isKeyDown(w, 344);
        if (!ctrl || !shift || mc.screen != null) return false;
        for (int k = 32; k <= 335; k++) if (InputConstants.isKeyDown(w, k)) return false;
        for (KeyMapping m : new KeyMapping[] { mc.options.keyAttack, mc.options.keyUse, mc.options.keyPickItem }) if (m.isDown()) return false;
        return true;
    }

    @SubscribeEvent
    public static void onClientTick(ClientTickEvent.Post e) {
        Minecraft mc = Minecraft.getInstance();
        if (mc.level == null || mc.player == null || mc.isPaused()) return;
        swirling = combo(mc);
        for (Player p : mc.level.players()) {
            if (!p.isUsingItem() || p.getTicksUsingItem() != 3 || p.distanceToSqr(mc.player) > 24 * 24) continue;
            Bottles.Kind k = Bottles.KINDS.get(p.getUseItem().getItem());
            if (k == null || k.cork() == null || !k.cork().startsWith("cork")) continue;
            Vec3 look = p.getViewVector(1), right = look.cross(new Vec3(0, 1, 0)).normalize();
            boolean first = p == mc.player && mc.options.getCameraType().isFirstPerson();
            Vec3 at = p.getEyePosition().add(look.scale(first ? 0.55 : 0.4)).add(right.scale(first ? 0.10 : 0.12)).add(0, first ? -0.06 : -0.10, 0);
            if (PotionsConfig.on(PotionsConfig.SHARDS)) Bits.add(Bits.Shard.cork(mc.level, at, right.scale(0.09).add(0, 0.17, 0).add(look.scale(0.06)).add(p.getDeltaMovement().scale(0.6)), mc.level.random));
            mc.level.playLocalSound(at.x, at.y, at.z, SoundEvents.BUBBLE_COLUMN_BUBBLE_POP, SoundSource.PLAYERS, 0.5f, 1.5f + 0.2f * mc.level.random.nextFloat(), false);
        }
    }
}
