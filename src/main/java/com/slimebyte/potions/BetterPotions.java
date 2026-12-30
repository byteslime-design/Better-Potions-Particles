package com.slimebyte.potions;

import net.neoforged.api.distmarker.Dist;
import net.neoforged.fml.ModContainer;
import net.neoforged.fml.common.Mod;

/** Better Potions & Particles. Everything it does happens on the player's own screen, so a server never loads it. */
@Mod(value = "better_potions_particles", dist = Dist.CLIENT)
public final class BetterPotions {

    public BetterPotions(ModContainer mod) {
        PotionsConfig.register(mod);
    }
}
