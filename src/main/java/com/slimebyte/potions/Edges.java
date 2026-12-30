package com.slimebyte.potions;

import java.util.Comparator;
import java.util.List;

import com.mojang.blaze3d.systems.RenderSystem;

import net.minecraft.client.DeltaTracker;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.client.renderer.texture.TextureAtlasSprite;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.Mth;
import net.minecraft.world.effect.MobEffectInstance;

import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.RegisterGuiLayersEvent;

/** Your own effects, softly at the edge of the screen: a glow as they begin, then only a hint and a few pictures drifting by. */
@EventBusSubscriber(modid = "better_potions_particles", bus = EventBusSubscriber.Bus.MOD, value = Dist.CLIENT)
public final class Edges {

    private Edges() {}

    private static final ResourceLocation FRAME = ResourceLocation.fromNamespaceAndPath(Bits.NS, "textures/gui/edge.png");

    @SubscribeEvent
    public static void onLayers(RegisterGuiLayersEvent e) {
        e.registerBelowAll(ResourceLocation.fromNamespaceAndPath(Bits.NS, "edges"), Edges::draw);
    }

    private static void draw(GuiGraphics g, DeltaTracker time) {
        Minecraft mc = Minecraft.getInstance();
        LocalPlayer p = mc.player;
        if (p == null || mc.level == null || mc.options.hideGui || !mc.options.getCameraType().isFirstPerson() || !PotionsConfig.on(PotionsConfig.EDGES) || p.getActiveEffects().isEmpty()) return;
        float pt = time.getGameTimeDeltaPartialTick(true), now = mc.level.getGameTime() + pt;
        List<MobEffectInstance> seen = p.getActiveEffects().stream().filter(MobEffectInstance::isVisible)
                .sorted(Comparator.comparingLong(i -> -Auras.SINCE.getOrDefault(i.getEffect(), 0L))).limit(3).toList();
        int w = g.guiWidth(), h = g.guiHeight(), n = 0;
        RenderSystem.enableBlend();
        RenderSystem.defaultBlendFunc();
        RenderSystem.disableDepthTest();
        RenderSystem.depthMask(false);
        for (MobEffectInstance i : seen) {
            RenderSystem.enableBlend();                                   // drawing a tinted picture below switches it off again
            float t = now - Auras.SINCE.getOrDefault(i.getEffect(), 0L), start = 1 - Look.ease((t - 6) / 34), in = Look.ease(t / 5);
            float end = i.isInfiniteDuration() ? 1 : Look.ease((i.getDuration() - pt) / 20);
            int c = i.getEffect().value().getColor();
            float r = (c >> 16 & 255) / 255f, gr = (c >> 8 & 255) / 255f, b = (c & 255) / 255f, pulse = 0.85f + 0.15f * Mth.sin(now * 0.10f + n);
            g.setColor(r, gr, b, in * end * (0.26f * start + 0.09f * pulse / (1 + n * 0.5f)));
            g.blit(FRAME, 0, 0, 0, 0, w, h, w, h);
            g.setColor(1, 1, 1, 1);
            signs(g, Splash.look(i.getEffect()), c, now, n, in * end * (0.34f + 0.46f * start), w, h);
            n++;
        }
        RenderSystem.enableBlend();
        RenderSystem.depthMask(true);
        RenderSystem.enableDepthTest();
    }

    /** A few pictures travelling along the left and right edges, the way their effect moves. */
    private static void signs(GuiGraphics g, Look look, int color, float now, int n, float alpha, int w, int h) {
        boolean down = switch (look.way) {
            case SINK, TUMBLE, DRIFT_DOWN, FLUTTER, FEATHER, STAB -> true;
            default -> false;
        };
        for (int i = 0; i < 6; i++) {
            float q = Look.frac(i * 0.618f + n * 0.37f), life = 90 + 50 * q, u = Look.frac(now / life + q + i * 0.17f), side = i % 2;
            float away = 6 + 20 * Look.frac(q * 5.3f) + 5 * Mth.sin(now * 0.05f + i * 2);
            int size = 9 + (int) (6 * Look.frac(q * 3.1f));
            float x = side == 0 ? away : w - away - size, y = down ? Mth.lerp(u, -size, h * 0.9f) : Mth.lerp(u, h, h * 0.12f);
            TextureAtlasSprite s = Bits.sprite(look.frames == 1 ? look.sprite : look.sprite + "_" + (int) (now * 0.2f + i) % look.frames);
            boolean own = look != Look.OTHER && look != Look.WATER;
            g.blit((int) x, (int) y, 0, size, size, s, own ? 1 : (color >> 16 & 255) / 255f, own ? 1 : (color >> 8 & 255) / 255f, own ? 1 : (color & 255) / 255f, alpha * Mth.sin(u * Mth.PI));
        }
    }
}
