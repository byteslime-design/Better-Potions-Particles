package com.slimebyte.potions;

import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.function.ToIntFunction;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import com.mojang.math.Axis;

import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.renderer.BlockEntityWithoutLevelRenderer;
import net.minecraft.client.renderer.LightTexture;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.block.model.ItemOverrides;
import net.minecraft.client.renderer.entity.EntityRenderer;
import net.minecraft.client.renderer.entity.EntityRendererProvider;
import net.minecraft.client.renderer.entity.ItemRenderer;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.client.renderer.texture.TextureAtlas;
import net.minecraft.client.resources.model.BakedModel;
import net.minecraft.client.resources.model.ModelResourceLocation;
import net.minecraft.core.component.DataComponents;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.projectile.ItemSupplier;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemDisplayContext;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.UseAnim;
import net.minecraft.world.item.alchemy.PotionContents;
import net.minecraft.world.phys.Vec3;

import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.EntityRenderersEvent;
import net.neoforged.neoforge.client.event.ModelEvent;
import net.neoforged.neoforge.client.extensions.common.IClientItemExtensions;
import net.neoforged.neoforge.client.extensions.common.RegisterClientExtensionsEvent;
import net.neoforged.neoforge.client.model.BakedModelWrapper;

import org.joml.Matrix3f;
import org.joml.Matrix4f;
import org.joml.Vector3f;

/** Draws every bottle: the liquid first, whatever floats in it, then the cork and the glass round it all. */
public final class Bottles {

    private Bottles() {}

    /** What belongs to one kind of bottle. */
    record Kind(Liquid.Shape shape, String cork, ToIntFunction<ItemStack> color, java.util.function.Function<ItemStack, Look> look, boolean glows) {}

    static final Map<Item, Kind> KINDS = new LinkedHashMap<>();
    private static final Map<String, BakedModel> CORKS = new HashMap<>();

    static {
        Liquid.Shape round = new Liquid.Shape(8.6f, Inside.ROUND), lower = new Liquid.Shape(7.6f, Inside.ROUND), flask = new Liquid.Shape(6.9f, Inside.FLASK), jar = new Liquid.Shape(8.8f, Inside.JAR);
        ToIntFunction<ItemStack> potion = s -> {
            PotionContents c = s.getOrDefault(DataComponents.POTION_CONTENTS, PotionContents.EMPTY);
            return c.hasEffects() || c.customColor().isPresent() ? c.getColor() & 0xFFFFFF : Splash.WATER;
        };
        java.util.function.Function<ItemStack, Look> in = s -> Splash.looks(s.getOrDefault(DataComponents.POTION_CONTENTS, PotionContents.EMPTY)).get(0);
        KINDS.put(Items.POTION, new Kind(round, "cork", potion, in, false));
        KINDS.put(Items.SPLASH_POTION, new Kind(flask, "cork", potion, in, false));
        KINDS.put(Items.LINGERING_POTION, new Kind(lower, null, potion, in, false));
        KINDS.put(Items.HONEY_BOTTLE, new Kind(jar, "lid", s -> 0xF6A01E, s -> Look.SATURATION, false));
        KINDS.put(Items.OMINOUS_BOTTLE, new Kind(round, "cork_dark", s -> 0x1F5A66, s -> Look.BAD_OMEN, false));
        KINDS.put(Items.EXPERIENCE_BOTTLE, new Kind(round, "cork", s -> 0xB4E62E, s -> Look.GLOWING, true));
        KINDS.put(Items.DRAGON_BREATH, new Kind(flask, "cork", s -> 0xD46AC8, s -> Look.TRIAL_OMEN, true));
    }

    // ================================================================== joining the game
    @EventBusSubscriber(modid = "better_potions_particles", bus = EventBusSubscriber.Bus.MOD, value = Dist.CLIENT)
    public static final class Setup {
        private static ModelResourceLocation cork(String name) {
            return ModelResourceLocation.standalone(ResourceLocation.fromNamespaceAndPath(Bits.NS, "item/" + name));
        }

        @SubscribeEvent
        public static void onModels(ModelEvent.RegisterAdditional e) {
            for (String c : List.of("cork", "cork_dark", "lid")) e.register(cork(c));
        }

        @SubscribeEvent
        public static void onBaked(ModelEvent.ModifyBakingResult e) {
            for (Item i : KINDS.keySet()) e.getModels().computeIfPresent(ModelResourceLocation.inventory(BuiltInRegistries.ITEM.getKey(i)), (k, m) -> new Glass(m, true));
            e.getModels().computeIfPresent(ModelResourceLocation.inventory(BuiltInRegistries.ITEM.getKey(Items.GLASS_BOTTLE)), (k, m) -> new Glass(m, false));
            for (String c : List.of("cork", "cork_dark", "lid")) CORKS.put(c, e.getModels().get(cork(c)));
        }

        @SubscribeEvent
        public static void onExtensions(RegisterClientExtensionsEvent e) {
            IClientItemExtensions ours = new IClientItemExtensions() {
                private Renderer renderer;

                @Override
                public BlockEntityWithoutLevelRenderer getCustomRenderer() {
                    if (renderer == null) renderer = new Renderer();
                    return renderer;
                }
            };
            for (Item i : KINDS.keySet()) if (!e.isItemRegistered(i)) e.registerItem(ours, i);
        }

        @SubscribeEvent
        public static void onRenderers(EntityRenderersEvent.RegisterRenderers e) {
            e.registerEntityRenderer(EntityType.POTION, Thrown::new);
            e.registerEntityRenderer(EntityType.EXPERIENCE_BOTTLE, Thrown::new);
        }
    }

    /** The glass itself. Remembers who is about to have it drawn, so the liquid knows whose hand it is in. */
    private static final class Glass extends BakedModelWrapper<BakedModel> {
        private final ItemOverrides who = new ItemOverrides() {
            @Override
            public BakedModel resolve(BakedModel m, ItemStack s, ClientLevel level, LivingEntity e, int seed) {
                holder = e;
                return Glass.this;
            }
        };

        private final boolean liquid;

        Glass(BakedModel m, boolean liquid) {
            super(m);
            this.liquid = liquid;
        }

        @Override
        public boolean isCustomRenderer() {
            return liquid;
        }

        @Override
        public ItemOverrides getOverrides() {
            return who;
        }

        @Override
        public BakedModel applyTransform(ItemDisplayContext c, PoseStack ps, boolean left) {
            if (c == ItemDisplayContext.THIRD_PERSON_RIGHT_HAND || c == ItemDisplayContext.THIRD_PERSON_LEFT_HAND) {
                PoseStack plain = new PoseStack();
                originalModel.applyTransform(c, plain, left);
                if (Chug.hold(holder, left, ps, plain.last().pose())) return this;
            }
            originalModel.applyTransform(c, ps, left);
            return this;
        }
    }

    private static LivingEntity holder;
    private static int flying;                                      // id of the thrown bottle being drawn, 0 for none

    // ================================================================== how full
    /** 1 for a full bottle, running down to 0 while somebody drinks it. */
    static float amount(LivingEntity e, ItemStack s, float pt) {
        if (e == null || !e.isUsingItem() || e.getUseItem() != s) return Chug.refill(e, pt);
        float all = Math.max(8, s.getUseDuration(e) - 3), t = (e.getTicksUsingItem() + pt - 5) / (all - 5);
        if (t <= 0) return Chug.refill(e, pt);
        // it goes down gulp by gulp
        float gulps = 5, k = t * gulps, whole = (float) Math.floor(k);
        return Math.min(Chug.refill(e, pt), 1 - Math.min(1, (whole + Look.ease((k - whole) / 0.75f)) / gulps));
    }

    // ================================================================== drawing
    private static final ResourceLocation TEXTURE = ResourceLocation.fromNamespaceAndPath(Bits.NS, "textures/entity/liquid.png");
    private static final Map<Integer, Liquid.Slosh> SLOSH = new HashMap<>();

    /** Finished liquid shapes for bottles that hang still, so a chest full of potions costs next to nothing. */
    private static final Map<Long, float[]> STILL = new LinkedHashMap<>(64, 0.75f, true) {
        @Override
        protected boolean removeEldestEntry(Map.Entry<Long, float[]> e) {
            return size() > 160;
        }
    };

    private static final class Renderer extends BlockEntityWithoutLevelRenderer {
        Renderer() {
            super(Minecraft.getInstance().getBlockEntityRenderDispatcher(), Minecraft.getInstance().getEntityModels());
        }

        @Override
        public void renderByItem(ItemStack s, ItemDisplayContext where, PoseStack ps, MultiBufferSource buffers, int light, int overlay) {
            Kind k = KINDS.get(s.getItem());
            Minecraft mc = Minecraft.getInstance();
            BakedModel glass = mc.getItemRenderer().getItemModelShaper().getItemModel(s);
            LivingEntity e = holder;
            if (k == null) return;
            float pt = mc.getTimer().getGameTimeDeltaPartialTick(true), amount = amount(e, s, pt);
            boolean open = e != null && (e.isUsingItem() && e.getUseItem() == s || Chug.open(e) && s.getUseAnimation() == UseAnim.DRINK && s == e.getMainHandItem());
            if (amount > 0.004f) liquid(k, s, where, ps, buffers, light, overlay, e, amount, pt);
            if (k.cork != null && !open && CORKS.get(k.cork) != null) draw(mc.getItemRenderer(), CORKS.get(k.cork), s, ps, buffers, light, overlay);
            draw(mc.getItemRenderer(), glass, s, ps, buffers, light, overlay);
        }

        private static void draw(ItemRenderer r, BakedModel m, ItemStack s, PoseStack ps, MultiBufferSource buffers, int light, int overlay) {
            for (BakedModel pass : m.getRenderPasses(s, true)) for (RenderType t : pass.getRenderTypes(s, true)) r.renderModelLists(pass, s, light, overlay, ps, buffers.getBuffer(t));
        }

        private static void liquid(Kind k, ItemStack s, ItemDisplayContext where, PoseStack ps, MultiBufferSource buffers, int light, int overlay, LivingEntity e, float amount, float pt) {
            boolean gui = where == ItemDisplayContext.GUI;
            PoseStack.Pose pose = ps.last();
            Matrix4f m = pose.pose();
            Vector3f up = new Vector3f(0, gui ? -1 : 1, 0);
            float stir = 0, now = seconds(pt);
            boolean still = true;
            if (PotionsConfig.on(PotionsConfig.LIQUID)) {
                int id = e != null ? e.getId() * 4 + (where == ItemDisplayContext.THIRD_PERSON_LEFT_HAND || where == ItemDisplayContext.FIRST_PERSON_LEFT_HAND ? 1 : 0) + (where.firstPerson() ? 2 : 0) : flying != 0 ? -flying : 0;
                if (!gui && id != 0) {
                    Vector3f mid = m.transformPosition(new Vector3f(0.5f, 0.36f, 0.5f));
                    Vec3 cam = Minecraft.getInstance().gameRenderer.getMainCamera().getPosition();
                    if (SLOSH.size() > 96) SLOSH.clear();
                    Liquid.Slosh sl = SLOSH.computeIfAbsent(id, i -> new Liquid.Slosh());
                    sl.move(mid.x + cam.x, mid.y + cam.y, mid.z + cam.z, now);
                    up.set(sl.up[0], sl.up[1], sl.up[2]);
                    stir = sl.stir;
                    still = false;
                }
                new Matrix3f(m).invert().transform(up).normalize();    // "up" as the bottle sees it
            } else up.set(0, 1, 0);

            int color = k.color.applyAsInt(s);
            Look look = k.look.apply(s);
            boolean glows = k.glows || look.glow && !gui;
            int lit = gui ? light : glows ? LightTexture.pack(Math.max(LightTexture.block(light), k.glows ? 15 : 11), LightTexture.sky(light)) : light;
            VertexConsumer out = buffers.getBuffer(RenderType.entityCutoutNoCull(TEXTURE));
            float level;
            if (still) {
                int qa = Math.round(amount * 64), qx = Math.round(up.x * 50) + 50, qy = Math.round(up.y * 50) + 50, qz = Math.round(up.z * 50) + 50;
                long key = ((((long) System.identityHashCode(k.shape) << 7 | qa) << 7 | qx) << 7 | qy) << 7 | qz;
                float[] shape = STILL.get(key);
                if (shape == null) {
                    float l = k.shape.level(up.x, up.y, up.z, amount);
                    Store st = new Store();
                    Liquid.build(k.shape, up.x, up.y, up.z, l, st);
                    shape = st.done(l);
                    STILL.put(key, shape);
                }
                level = shape[shape.length - 1];
                for (int i = 0; i + 10 <= shape.length; i += 10)
                    put(out, pose, shape[i], shape[i + 1], shape[i + 2], shape[i + 3], shape[i + 4], Shades.liquid(color, shape[i + 5], shape[i + 6] > 0), overlay, lit, shape[i + 7], shape[i + 8], shape[i + 9]);
            } else {
                level = k.shape.level(up.x, up.y, up.z, amount);
                Liquid.build(k.shape, up.x, up.y, up.z, level, (x, y, z, u, v, depth, top, nx, ny, nz) -> put(out, pose, x, y, z, u, v, Shades.liquid(color, depth, top), overlay, lit, nx, ny, nz));
            }
            inside(look, k.shape, up, level, amount, color, stir, now, out, pose, overlay, lit);
        }

        private static float seconds(float pt) {
            Minecraft mc = Minecraft.getInstance();
            return mc.level == null ? 0 : (mc.level.getGameTime() % 72000 + pt) / 20f;
        }

        static void put(VertexConsumer out, PoseStack.Pose pose, float x, float y, float z, float u, float v, int c, int overlay, int light, float nx, float ny, float nz) {
            out.addVertex(pose, (x + 8) / 16, y / 16, (z + 8) / 16).setColor(0xFF000000 | c).setUv(u, v).setOverlay(overlay).setLight(light).setNormal(pose, nx, ny, nz);
        }

        // ------------------------------------------------------------------ whatever floats in it
        private static float rnd(int i, int n) {
            int h = i * 374761393 + n * 668265263;
            h = (h ^ h >>> 13) * 1274126177;
            return ((h ^ h >>> 16) & 0xFFFF) / 65535f;
        }

        /** Little cubes against the glass: bubbles, sparks, grains... each effect stirs its own way. */
        private static void inside(Look look, Liquid.Shape b, Vector3f up, float level, float amount, int color, float stir, float t, VertexConsumer out, PoseStack.Pose pose, int overlay, int light) {
            Look.In in = look.in;
            int pale = Shades.mix(color, 0xFFFFFF, 0.62f), dark = Shades.deep(color, 0.42f), n;
            float low = b.y[0] + 0.3f, high = b.y[0] + 6.4f;
            switch (in) {
                case FIZZ -> n = 11;
                case SWIRL -> n = 14;
                case RUSH -> n = 10;
                case BUBBLES, EMBERS, STARS -> n = 8;
                case CALM -> n = 2;
                default -> n = 7;
            }
            for (int i = 0; i < n; i++) {
                float a = rnd(i, 1) * 6.283f, q = rnd(i, 2), size = 0.20f + 0.16f * rnd(i, 3), y, c = 1, u;
                int col = pale;
                boolean shine = false;
                switch (in) {
                    case FIZZ -> { u = Look.frac(t * (0.55f + 0.5f * q) + q); y = Mth.lerp(u, low, high); a += 0.25f * Mth.sin(t * 5 + i); size *= 0.6f + 0.7f * u; }
                    case EMBERS -> { u = Look.frac(t * (0.22f + 0.2f * q) + q); y = Mth.lerp(u, low, high); a += 0.4f * Mth.sin(t * 1.7f + i * 2); col = i % 2 == 0 ? 0xFFE27A : 0xFF9A3C; shine = true; c = 1 - u * 0.6f; }
                    case SPARKLE -> { u = Look.frac(t * 0.5f + q); y = Mth.lerp(rnd(i, 4), low, high); c = 1.6f * Look.hump(u, 0.12f, 0.45f); col = 0xFFFFFF; shine = true; }
                    case STARS -> { y = Mth.lerp(rnd(i, 4), low, high); a += t * 0.12f; c = 0.7f + 0.6f * Mth.sin(t * (2 + q) + i * 1.9f); col = i % 3 == 0 ? 0xFFFFFF : 0xD8E4FF; shine = true; size *= 0.8f; }
                    case SWIRL -> { u = i / (float) n; y = Mth.lerp(u, low, high); a = u * 9 - t * 1.6f; size = 0.30f; c = 1; }
                    case SMOKE -> { u = Look.frac(t * 0.10f + q); y = Mth.lerp(u, low, high); a += 0.5f * Mth.sin(t * 0.6f + i); size = 0.42f; col = dark; c = Mth.sin(u * 3.14f); }
                    case SETTLE -> { u = Look.frac(t * (0.10f + 0.08f * q) + q); y = Mth.lerp(u, high, low); col = dark; size = 0.26f; }
                    case FEATHER -> { u = Look.frac(t * (0.09f + 0.05f * q) + q); y = Mth.lerp(u, high, low); a += 0.55f * Mth.sin(t * 1.5f + i * 2.1f); col = 0xFFFFFF; size = 0.24f; }
                    case LIFT -> { u = Look.frac(t * (0.12f + 0.08f * q) + q); y = Mth.lerp(u, low, high); a += u * 2.6f; col = 0xFFFFFF; size = 0.30f; }
                    case PULSE -> { y = Mth.lerp(rnd(i, 4), low, high); u = Look.frac(t * 1.1f); c = 0.55f + 0.9f * (Look.hump(u, 0.08f, 0.25f) + 0.6f * Look.hump(u - 0.22f, 0.07f, 0.28f)); }
                    case RUSH -> { y = Mth.lerp(rnd(i, 4), low, high); a += t * (2.8f + 1.6f * q); size *= 0.85f; }
                    case HOP -> { u = Look.frac(t * (0.7f + 0.25f * q) + q); y = low + (high - low) * 0.75f * 4 * u * (1 - u); }
                    default -> { u = Look.frac(t * (0.20f + 0.16f * q) + q); y = Mth.lerp(u, low, high); a += 0.18f * Mth.sin(t * 2.2f + i); size *= 0.7f + 0.5f * u; }
                }
                if (up.y < 0) y = low + high - y;                    // bubbles still rise when the bottle is upside down
                cube(b, up, level, a, y, size * c, col, out, pose, overlay, shine ? 0xF000F0 : light);
            }
            // shaken bottles foam at the top
            for (int i = 0; i < 10 && stir > 0.12f; i++) {
                float a = rnd(i, 7) * 6.283f + t * 0.5f, size = (0.20f + 0.2f * rnd(i, 8)) * Math.min(1, stir * 1.6f);
                Vector3f p = new Vector3f(Mth.cos(a), 0, Mth.sin(a)).mul(b.radius(6) * (0.4f + 0.5f * rnd(i, 9)));
                float y = Math.abs(up.y) < 0.15f ? 6 : (level - p.x * up.x - p.z * up.z) / up.y;
                if (y > b.y[0] && y < b.y[b.y.length - 1] && p.x * p.x + p.z * p.z < b.radius(y) * b.radius(y)) box(p.x, y, p.z, size, Shades.mix(color, 0xFFFFFF, 0.7f), out, pose, overlay, light);
            }
        }

        private static void cube(Liquid.Shape b, Vector3f up, float level, float a, float y, float size, int color, VertexConsumer out, PoseStack.Pose pose, int overlay, int light) {
            if (size < 0.05f) return;
            float r = b.radius(y) * 0.965f, x = Mth.cos(a) * r, z = Mth.sin(a) * r;
            if (x * up.x + y * up.y + z * up.z > level - size) return;
            box(x, y, z, size, color, out, pose, overlay, light);
        }

        private static void box(float x, float y, float z, float s, int c, VertexConsumer out, PoseStack.Pose pose, int overlay, int light) {
            for (int f = 0; f < 6; f++) {
                int axis = f / 2, d = f % 2 * 2 - 1;
                for (int i = 0; i < 4; i++) {
                    float p = i == 0 || i == 3 ? -s : s, q = i < 2 ? -s : s;
                    float dx = axis == 0 ? d * s : p, dy = axis == 1 ? d * s : axis == 0 ? p : q, dz = axis == 2 ? d * s : q;
                    put(out, pose, x + dx, y + dy, z + dz, 0.02f, 0.02f, c, overlay, light, axis == 0 ? d : 0, axis == 1 ? d : 0, axis == 2 ? d : 0);
                }
            }
        }
    }

    /** Collects a finished shape: x y z u v depth top nx ny nz for every corner, and the level at the very end. */
    private static final class Store implements Liquid.Out {
        private float[] a = new float[4096];
        private int n;

        @Override
        public void vertex(float x, float y, float z, float u, float v, float depth, boolean top, float nx, float ny, float nz) {
            if (n + 12 > a.length) a = java.util.Arrays.copyOf(a, a.length * 2);
            for (float f : new float[] { x, y, z, u, v, depth, top ? 1 : 0, nx, ny, nz }) a[n++] = f;
        }

        float[] done(float level) {
            float[] r = java.util.Arrays.copyOf(a, n + 1);
            r[n] = level;
            return r;
        }
    }

    // ================================================================== in the air
    /** A thrown bottle really turns over in the air, instead of always facing you. */
    static final class Thrown<T extends Entity & ItemSupplier> extends EntityRenderer<T> {
        private final ItemRenderer items;

        Thrown(EntityRendererProvider.Context c) {
            super(c);
            items = c.getItemRenderer();
        }

        @Override
        public void render(T e, float yaw, float pt, PoseStack ps, MultiBufferSource buffers, int light) {
            if (e.tickCount < 2 && entityRenderDispatcher.camera.getEntity().distanceToSqr(e) < 12.25) return;
            Vec3 v = e.getDeltaMovement();
            float heading = (float) Mth.atan2(v.x, v.z), spin = (e.tickCount + pt) * 24 + e.getId() * 47 % 360;
            ps.pushPose();
            ps.translate(0, 0.12f, 0);
            ps.mulPose(Axis.YP.rotation(heading));
            ps.mulPose(Axis.XP.rotationDegrees(spin));
            ps.mulPose(Axis.ZP.rotationDegrees(14));
            ps.scale(1.15f, 1.15f, 1.15f);
            ps.translate(0, -0.10f, 0);
            flying = e.getId();
            items.renderStatic(e.getItem(), ItemDisplayContext.GROUND, light, OverlayTexture.NO_OVERLAY, ps, buffers, e.level(), e.getId());
            flying = 0;
            ps.popPose();
            super.render(e, yaw, pt, ps, buffers, light);
        }

        @Override
        public ResourceLocation getTextureLocation(T e) {
            return TextureAtlas.LOCATION_BLOCKS;
        }
    }
}
