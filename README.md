<p align="center">
  <img src="docs/banner.png" alt="Better Potions & Particles">
</p>

# Better Potions & Particles

Potions, effects and particles, brought to life. A visual mod for Minecraft 1.21.1 on NeoForge. Only you need it: it works on any server, and nothing about the gameplay changes.

## Bottles
- **Real liquid.** It stays level, sloshes when you move and drains gulp by gulp as you drink.
- **3D glass and corks** for potions, splash and lingering potions, honey, ominous bottles, bottles o' enchanting and dragon's breath.
- **Proper drinking**, in first and third person. The cork pops off, the bottle goes to your lips and your head tips back.
- Hold **Ctrl + Shift** with a bottle in your hand to swirl it.

## Splashes
- Bottles **shatter** into glass, droplets, mist and a puddle in the potion's color.
- **The harder you throw, the wilder the puddle.** Lob it for a soft round one, slam it down for a spiky one.
- Puddles are cut along block edges. Mine a block and only that part of the puddle goes.
- Lingering potions turn into rolling mist.

## Effects and particles
- **Each of the 39 effects has its own look:** feathers for Slow Falling, bubbles for Poison, embers for Strength and so on.
- Your own effects glow softly at the edges of the screen.
- New hearts, crits, flames, explosions and totems.

## Settings
**Mods > Better Potions & Particles > Config.** Every part can be switched off on its own.

| Setting | What it does |
|---|---|
| Fade away | On: shards and puddles fade after 15 seconds. Off: they stay until you leave the world |
| Fade time | How long that takes |
| Amount | How many particles there are. Lower is faster |

## Install
1. Install [NeoForge](https://neoforged.net) for Minecraft 1.21.1.
2. Download the jar from the [Releases](../../releases) page and put it in your `mods` folder.

## Build it yourself
You need Java 21. Run `gradlew build` and look in `build/libs`.

## What is where
| | |
|---|---|
| `src/main/java/com/slimebyte/potions` | The code |
| `src/main/resources` | Models, textures and text |
| `art` | Scripts that made the bottles and particle pictures |

<details>
<summary>The code, file by file</summary>

| File | What it does |
|---|---|
| `Liquid.java` | The liquid: always level, always the same amount |
| `Inside.java`, `Shades.java` | The inside shape of each bottle, and the liquid colors |
| `Bottles.java` | Draws every bottle: liquid, cork, glass |
| `Hands.java` | First person: taking out, drinking, throwing, swirling |
| `Chug.java` | Third person: drinking |
| `Splash.java` | A bottle breaks: how hard, and what flies where |
| `Bits.java` | Shards, puddles, drops, mist |
| `Look.java`, `Auras.java` | The look of each effect, and putting it around players and mobs |
| `Edges.java` | The glow at the edges of the screen |
| `Sparks.java` | Hearts, crits, flames, explosions, totems |
| `PotionsConfig.java`, `BetterPotions.java` | Settings and start-up |

