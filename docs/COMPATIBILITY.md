# Together with other mods

Tested on 25 December 2026 with Minecraft 1.21.1. What that means:

- The game started with Damascium and the mod, opened a world, and went through the same scene each time: grass, glass, chests, signs, beds, item frames, mobs, water, fire, rain, a torch in the hand at night, a flight over land and sea.
- **Same picture** means that somebody looked at pictures of it next to those of Minecraft's own renderer with the same mod.
- **Runs** means that it started and played without new errors in the log. What the mod adds was not tried out, or not compared.

All of this is about 1.21.1. On newer versions only Distant Horizons 3.5.0 was tried ([what works there](VERSIONS.md)), and the same mods are refused, Honeydusk as well.

Several mods were in the game at once, about ten each. A mod that only does something on a server, in a menu or after a key was pressed may still have a problem that nobody saw. If you find one, please open an issue.

## Do not work together

| Mod | Why | Instead |
|---|---|---|
| Sodium, Iris, Nvidium, VulkanMod, Canvas, OptiFabric | draw the terrain or shader packs themselves. The game says so at the start | Damascium does both |
| Better Block Entities 1.3.5, Chloride 2.0.3, Cull Less Leaves 1.4.2, Shadowy Path Blocks 4.1.0, Iris Flywheel Compat 2.0.5 | are parts of Sodium or Iris and do not start without them | equal chests, signs and banners are drawn at once anyway, and *Holes in leaves* in the settings fills the leaves far away, which hides what is inside of trees. There is nothing for soft shadows on paths yet |
| Particle Rain 4.0.5 together with Particle Core 0.3.3 | crash each other as soon as it rains, in code that is not ours. Each of them alone runs | take one of them |

## Shader packs

Tested on 26 December 2026 with Minecraft 1.21.1, each pack as it comes from Modrinth, with 8 chunks and 128 chunks of distant land behind them. There are pictures of each from the shore in the morning, from 120 blocks above the sea, and at sunset.

- **As with Iris** means that they were compared with pictures of Iris and Distant Horizons from the same places. Distant Horizons showed 256 chunks there, so its haze begins further away.
- **As blocks** means that the pack knows nothing about distant land. Damascium draws it with the programs that the pack has for blocks, so it gets the same light, haze and shadows.

| Pack | Version | Result |
|---|---|---|
| AstraLex | 93.0 | as blocks |
| Bliss | 2.1.2 | as with Iris |
| BSL | 10.1.10 | as with Iris |
| Complementary Reimagined | r5.10.1 | as with Iris |
| Complementary Unbound | r5.10.1 | as with Iris |
| Hysteria | 1.2.1 | as with Iris |
| I Like Vanilla | 1.5.0b | as with Iris, and the clouds of Minecraft stay, which Distant Horizons takes away |
| Insanity | 1.650 | as blocks |
| Kappa | 5.3 | as blocks |
| MakeUp Ultra Fast | 9.6b | as with Iris |
| Mellow | 3.5.1 | as with Iris, also the light ring in the water where the chunks end |
| Miniature | 2.19 | as blocks. Its thick haze hides most of it, as the pack wants |
| Noble | 1.9.9 | as with Iris, once two calls are taken out of the pack that Iris for 1.21.1 does not know (`dh_hasTexture`, `dh_sampleTexture`). Without that Iris does not load it, Damascium does |
| Nostalgia | 5.1 | as blocks |
| Photon | 1.4 | as with Iris |
| Potato | 1.0d | as blocks |
| Rethinking Voxels | r0.1-beta9 | as with Iris |
| Shrimple | 0.12 | as with Iris, also the fine line in the water where the chunks end |
| Sildur's Vibrant | 2.03 | as blocks |
| Solas | 3.10 | as with Iris. From high above, the end of the chunks shows a little more in the water |
| Spooklementary | 2.0.4 | as with Iris |
| Super Duper Vanilla | 1.3.9.h2 | as with Iris |
| Vanilla Plus | 3.3 | as blocks |

Where a pack does not draw distant land up to the last chunk, there is no soft border between the two. That is so with I Like Vanilla, Mellow, Noble, Rethinking Voxels and Solas.

## NoRisk Client

It puts its own Sodium into every profile, so the game stops at the start. In the launcher, open the profile, go to *NoRisk Mods*, choose *NoRisk Production* and switch Sodium off. WaveyCapes, ImmediatelyFast, FerriteCore and Lithium can go too, Damascium does what they do. The pack *NRC Standalone* comes without Sodium.

Both ways started and opened a world with all mods of NoRisk from December 2026. What needs a login was not tried.

## Fabric

| Mod | Version | Result |
|---|---|---|
| 3D Skin Layers | 1.12.0 | runs |
| Animatica | 0.6.1 | runs |
| AsyncParticles | 21.1.5.1-alpha.2 | runs. With shader packs all particles are drawn at one place then |
| Athena, Chipped | 4.0.6, 4.0.2 | runs, their blocks were not in the scene |
| BadOptimizations | 3.0.1 | runs |
| Better Clouds | 1.13.11 | same picture |
| BetterF3 | 11.0.3 | runs |
| BetterGrassify | 1.8.7 | same picture |
| Blur+ | 6.3.1 | runs |
| Bobby | 5.2.4.1 | runs |
| C2ME | 0.4.0-alpha.0.30 | runs. Damascium leaves chunks and new land to it |
| CIT Resewn | 1.2.2 | runs, without a resource pack for it |
| Continuity | 3.0.0 | same picture, connected glass and bookshelves, also with our shader pack |
| Controlify | 3.0.1 | runs |
| Cull Leaves | 4.1.1 | same picture |
| CustomSkinLoader | 15.2 | runs |
| Dynamic Crosshair | 9.11 | runs |
| Dynamic FPS | 3.11.4 | runs |
| Effective | 2.4.8 | same picture, also with shader packs |
| Enhanced Block Entities | 0.10.2 | same picture |
| EnhancedVisuals | 1.8.36 | runs |
| Entity Model Features, Entity Texture Features | 3.3.17, 7.2.11 | runs, without a resource pack for them. Damascium leaves the models to them |
| EntityCulling | 1.12.3 | same picture |
| Fabric Seasons | 2.4.2-BETA | same picture |
| Fabrishot | 1.14.1 | runs |
| Falling Leaves | 1.17.1 | runs |
| FerriteCore | 7.0.3 | runs. Damascium leaves its part of the memory to it |
| First-person Model | 2.8.0 | same picture |
| Flashback | 0.39.10 | runs. Recordings were not played |
| Fusion | 1.3.18 | runs, without a resource pack for it |
| Gamma Utils | 2.1.3 | runs |
| Glowing Torchflower | 1.4.2 | runs |
| ImmediatelyFast | 1.6.15 | same picture. Damascium leaves drawing in groups to it |
| Immersive Aircraft | 1.7.0 | runs, nobody flew |
| Ixeris | 4.7.1 | runs |
| JourneyMap | 6.0.11 | same picture |
| Krypton | 0.2.8 | runs |
| LambdaBetterGrass | 2.0.4 | same picture |
| LambDynamicLights | 4.8.12 | same picture, a torch in the hand lights up the terrain |
| Litematica, MiniHUD, Tweakeroo | 0.19.61, 0.32.60, 0.21.61 | runs, no schematic was loaded |
| Lithium | 0.15.4 | runs. Damascium leaves its part of the world to it |
| Make Bubbles Pop | 0.3.0 | runs |
| Mod Menu | 11.0.5 | runs |
| Model Gap Fix | 1.6 | runs |
| ModernFix | 5.25.1 | runs |
| More Culling | 1.0.11 | same picture |
| Not Enough Animations | 1.12.8 | runs |
| Nuit, OptiBoxes (Skyboxify) | 1.0.0, 1.4 | runs, without a resource pack for them |
| OptiGUI | 2.3.0-beta.9 | runs, without a resource pack for it |
| Paginated Advancements | 2.5.1 | runs |
| Particle Core | 0.3.3 | runs, but see above |
| Particle Rain | 4.0.5 | runs, but see above |
| Pehkui | 3.8.3 | runs |
| Physics Mod | 3.0.37 | same picture, also its rain. No block was broken |
| Polytone | 5.3.10 | runs, without a resource pack for it |
| Puzzle | 2.3.0 | runs |
| Replay Mod | 2.6.28 | records. Recordings were not played |
| ScalableLux | 0.1.0.1 | runs. Damascium leaves the light to it |
| Shoulder Surfing Reloaded | 5.4.0 | same picture |
| Sodium Dynamic Lights | 2.0.2 | same picture, a torch in the hand lights up the terrain |
| Sodium Extras, Sodium Options API | 2.0.2, 2.2.0 | runs. What it changes in Sodium does nothing, its settings page is missing |
| Subtle Effects | 1.15.3 | runs |
| Supplementaries, Moonlight | 4.1.8, 3.9.7 | same picture |
| Tectonic, Terralith | 3.0.28, 2.6.2 | runs |
| Veil | 4.6.1 | same picture, also with shader packs |
| Visual Overhaul | 5.2.1 | runs |
| Visuality | 0.7.7 | runs |
| Wavey Capes | 1.11.4 | runs |
| What The Bucket | 21.1.1 | runs |
| WorldEdit | 7.3.8 | runs |
| Xaero's Minimap and World Map | 26.6.0, 1.47.0 | same picture |
| Zoomify | 2.15.2 | runs |

Axiom 6.2.1 could not be tested: its own library did not start on the computer that did the tests, with or without Damascium.

## NeoForge

These were all in the game at the same time, and the picture was the same as without them, apart from what they add:

Create 6.0.10 with Aeronautics, Aeroworks, AeroPortals, Deco, Deep Seas, Diesel Generators, Dragons Plus, Enchantment Industry, Framed, Ironworks, Jetpack, New Age, Pattern Schematics, Propulsion, Railways Navigator, Slice & Dice, Storage, Structures Arise and Ultimate Factory; Sable 2.0.6 and Veil; Distant Horizons 3.4.1, EntityCulling 1.12.3, Farmer's Delight 1.3.4, FerriteCore 7.0.3, Freecam 1.3.0, ImmediatelyFast 1.6.15, Inventory Profiles Next 2.2.5, Jade 15.10.6, JEI 19.76.1, Lithium 0.15.4, ModernFix 5.28.0, Neo Tinkers' 3.12.1, Simple Voice Chat 2.6.22, Sophisticated Backpacks 3.26.27, SprawlCrafting 2.0.0, Tectonic 3.0.28, Terralith 2.6.2, and Xaero's Minimap 26.6.0 and World Map 1.47.0.

With Sable the settings show no preview of the world behind them. Machines and ships of Create were not part of this scene.

Colorwheel needs Iris, and Separate Sable Render Distance needs Sodium. Both were left out, and the Colorwheel Patcher with them.
