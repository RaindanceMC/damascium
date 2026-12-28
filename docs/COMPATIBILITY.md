# Together with other mods

Tested on 25 December 2026 with Minecraft 1.21.1. What that means:

- The game started with Damascium and the mod, opened a world, and went through the same scene each time: grass, glass, chests, signs, beds, item frames, mobs, water, fire, rain, a torch in the hand at night, a flight over land and sea.
- **Same picture** means that somebody looked at pictures of it next to those of Minecraft's own renderer with the same mod.
- **Runs** means that it started and played without new errors in the log. What the mod adds was not tried out, or not compared.

All of this is about 1.21.1. What was tried on 26.4.1 has [its own section](#minecraft-2641). The versions in between start and pass their tests without other mods. The same mods are refused on all of them, Honeydusk as well.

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

With Damascium 0.1.0 on Minecraft 26.2 and newer, leave shader packs off next to NoRisk: items in hands lose some of their faces, and the pack can stop with an error until the game is started again. 0.1.1 is meant to fix both.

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

## Minecraft 26.4.1

Tested on 28 December 2026 with Fabric, about twelve mods at once, drawn by the processor with OpenGL. The scene is much like the one above, from the ground by day, at night with a torch in the hand and in rain, with the inventory and the settings open, and from the air. It was played once with Damascium and once with Minecraft's own renderer. Apart from the distant land of Damascium, which was on, the pictures were the same:

- **What things look like:** 3D Skin Layers 1.12.0, Continuity 3.0.1, Cull Leaves 4.1.2, Entity Model Features 3.3.16, Entity Texture Features 7.2.10, EntityCulling 1.12.3, Falling Leaves 2.0.10, First-person Model 2.8.0, LambDynamicLights 4.14.1, Not Enough Animations 1.12.8, Visuality 0.8.0, Wavey Capes 1.11.4
- **Performance:** BadOptimizations 3.0.2, C2ME 0.4.2-alpha.0.175, Clumps 26.4.1.1, Dynamic FPS 3.11.11, Entity View Distance 1.10.0, FerriteCore 9.0.0, ImmediatelyFast 1.18.1, Ixeris 4.7.1, Lithium 0.27.1, Particle Core 0.3.3, ScalableLux 0.3.0-alpha.0.11
- **Maps and menus:** AppleSkin 3.0.10, Better Advancements 0.6.0.85, Chat Heads 1.3.7, Controlify 4.1.0, Drippy Loading Screen 3.2.1, FancyMenu 3.11.3, Inventory Profiles Next 2.3.9, Jade 26.4.3, JEI 32.5.0.18, JourneyMap 6.0.12, Mod Menu 22.0.0-rc.3, Mouse Tweaks 2.32, No Chat Reports 2.22.0, Paginated Advancements 2.9.0, Roughly Enough Items 26.4.827, Shulker Box Tooltip 5.4.4, Status Effect Bars 1.0.13, Xaero's Minimap 26.6.4 and World Map 1.47.5, Zoomify 2.17.2
- **Sky, weather and sound:** AsyncParticles 26.4.5.1-alpha.2, Better Clouds 1.16.0-beta.7, Glowing Torchflower 1.4.2, LambdaBetterGrass 2.10.0, Make Bubbles Pop 0.4.0-beta.4, Nuit 1.0.0, Particle Rain 4.0.5, Physics Mod 3.2.8, Presence Footsteps 1.15.0, Simple Voice Chat 2.6.28, Skyboxify 3.6.2, Sound Physics Remastered 1.5.5, Subtle Effects 1.15.3, What The Bucket 26.4.1.1
- **Building and tools:** Athena 4.9.0, Axiom 6.2.1, Capes 1.5.10, Carpet 26.4.1, CustomSkinLoader 15.2, Dynamic Crosshair 9.16, Flashback 0.50.1, Fusion 1.3.20, Gamma Utils 3.2.3, Litematica 0.30.3, MiniHUD 0.42.2, OptiGUI 2.3.0-beta.11, Puzzle 2.3.1, Shoulder Surfing Reloaded 5.4.1, spark 1.10.203, Tweakeroo 0.31.3, WorldEdit 7.4.7-beta-01
- **New things in the world:** Terralith 3.0.0, Traveler's Backpack 11.5.3, Waystones 26.4.0.1

Nobody placed a schematic, played a recording, or used a resource pack for the mods that want one.

Distant Horizons 3.5.0 was in the game on a graphics card from NVIDIA, on Fabric without a pack and with BSL 10.1.10, Complementary Reimagined r5.9.3, I Like Vanilla 1.5.0b, MakeUp Ultra Fast 9.6b, Photon 1.4, Shrimple 0.12, Solas 3.10 and Super Duper Vanilla 1.3.9, and on NeoForge with BSL and Complementary Reimagined. Its land goes on where the chunks end with all of them. Packs that know nothing about distant land show none of Distant Horizons, as with Iris.

Sodium Extra and Reese's Sodium Options do not start without Sodium.

The same was done with NeoForge 26.4.1.5-beta and those of the mods that exist for it. The pictures were the same there, too:

- **What things look like:** 3D Skin Layers, Cull Leaves, Entity Model Features, Entity Texture Features, EntityCulling, First-person Model, LambDynamicLights, Not Enough Animations
- **Performance:** BadOptimizations, Clumps, Dynamic FPS 3.11.12, FerriteCore, ImmediatelyFast, Ixeris, Lithium, Particle Core, ScalableLux 0.3.0-alpha.0.19
- **Maps and menus:** Better Advancements, Chat Heads, Controlify, Inventory Profiles Next, Jade, JEI, JourneyMap, Mouse Tweaks, No Chat Reports, Paginated Advancements, Roughly Enough Items, Shulker Box Tooltip, Zoomify
- **Weather and sound:** AsyncParticles, Better Clouds, Glowing Torchflower, Make Bubbles Pop, Particle Rain, Physics Mod, Simple Voice Chat, Sound Physics Remastered, Subtle Effects, What The Bucket
- **Building and tools:** Athena, CustomSkinLoader, Dynamic Crosshair 9.16.1, Fusion, Gamma Utils, Puzzle, Shoulder Surfing Reloaded, spark, WorldEdit
- **New things in the world:** Terralith, Traveler's Backpack 11.5.2, Waystones

Versions are named where they differ from those above. FancyMenu 3.11.3, Nuit 1.0.0 and Xaero's Minimap 26.6.6 with World Map 1.47.7 crash with this NeoForge, also without Damascium. They were built for an earlier one.
