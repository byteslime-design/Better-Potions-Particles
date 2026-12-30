package com.slimebyte.potions;

import net.neoforged.api.distmarker.Dist;
import net.neoforged.fml.ModContainer;
import net.neoforged.fml.config.ModConfig;
import net.neoforged.fml.loading.FMLEnvironment;
import net.neoforged.neoforge.client.gui.ConfigurationScreen;
import net.neoforged.neoforge.client.gui.IConfigScreenFactory;
import net.neoforged.neoforge.common.ModConfigSpec;

/** Better Potions & Particles - settings, under Mods > Better Potions & Particles > Config. */
public final class PotionsConfig {

    private PotionsConfig() {}

    public static final ModConfigSpec SPEC;
    public static final ModConfigSpec.BooleanValue FADE, SHARDS, PUDDLES, DROPS, CLOUDS, LIQUID, HANDS, EFFECTS, EDGES, SPARKS;
    public static final ModConfigSpec.IntValue FADE_SECONDS, KEEP;
    public static final ModConfigSpec.DoubleValue AMOUNT;

    static {
        ModConfigSpec.Builder b = new ModConfigSpec.Builder();
        b.push("splashes");
        FADE = b.comment("Glass shards and puddles fade away. Turn this off and they stay until you leave the world").define("fadeAway", true);
        FADE_SECONDS = b.comment("How many seconds it takes them to fade").defineInRange("fadeSeconds", 15, 3, 600);
        KEEP = b.comment("The most shards and puddles kept at once; the oldest ones go first").defineInRange("mostKept", 1500, 100, 6000);
        SHARDS = b.define("shards", true);
        PUDDLES = b.define("puddles", true);
        DROPS = b.comment("Drops and mist when a bottle breaks").define("dropsAndMist", true);
        CLOUDS = b.comment("Lingering potions become a rolling mist").define("lingeringMist", true);
        b.pop();
        b.push("bottles");
        LIQUID = b.comment("Liquid that sloshes, stays level and drains as you drink").define("liquid", true);
        HANDS = b.comment("Own hand movements for bottles: drinking, throwing, swirling (Ctrl + Shift)").define("handMovements", true);
        b.pop();
        b.push("effects");
        EFFECTS = b.comment("Every effect gets its own particles instead of the same swirls").define("ownParticles", true);
        EDGES = b.comment("Your own effects show softly at the edges of the screen").define("screenEdges", true);
        b.pop();
        b.push("particles");
        SPARKS = b.comment("Better hearts, crits, explosions, flames and totems").define("betterParticles", true);
        AMOUNT = b.comment("How many particles this mod makes. 1 is normal").defineInRange("amount", 1.0, 0.1, 3.0);
        b.pop();
        SPEC = b.build();
    }

    /** Called from the mod's constructor. Does nothing on a dedicated server. */
    public static void register(ModContainer mod) {
        if (FMLEnvironment.dist != Dist.CLIENT) return;
        mod.registerConfig(ModConfig.Type.CLIENT, SPEC);
        Screens.add(mod);
    }

    /** Kept apart so a server never has to load a screen class. */
    private static final class Screens {
        static void add(ModContainer mod) {
            mod.registerExtensionPoint(IConfigScreenFactory.class, (IConfigScreenFactory) ConfigurationScreen::new);
        }
    }

    public static boolean on(ModConfigSpec.BooleanValue v) {
        return SPEC.isLoaded() && v.get();
    }

    public static float amount() {
        return SPEC.isLoaded() ? AMOUNT.get().floatValue() : 1;
    }
}
