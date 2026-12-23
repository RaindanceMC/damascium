<h1><img src="docs/marke/readme/banner.svg" width="100%" alt="Damascium"></h1>

Damascium makes Minecraft run faster and leaves the picture as it is. It is one mod instead of the usual pile of them, for Minecraft 1.21.1 with Fabric or NeoForge.

## What it does

- **Terrain:** the graphics card works out itself which faces you can see and draws only those. In a forest that is about a quarter of them.
- **Chunks:** several processor cores build them, those you are looking at first.
- **Mobs, items and chests:** what looks alike is drawn at once instead of one by one.
- **Memory:** blocks share what is the same about them. If you play alone, the world is in memory once instead of twice.
- **Screens:** a loading screen of its own, and video settings that show how long a frame takes while you change them. A title screen and world screens are there too, switched off until you want them.

The picture stays the one Minecraft draws. [docs/PROOF.md](docs/PROOF.md) explains why nothing visible is ever left out, and the startup test counts the pixels.

## What it replaces

| Leave out | because Damascium does it |
| --- | --- |
| Sodium, Indium, Reese's Sodium Options | draws the terrain and brings its own settings |
| Iris | draws with shader packs |
| ImmediatelyFast | draws mobs, items and text in groups |
| FerriteCore | saves memory |
| ModernFix | starts faster |
| Lithium | speeds up the world itself |

With Sodium or Iris next to Damascium the game stops at the start and says that they are incompatible. Remove Sodium and Iris then, even if the loader suggests another version of Damascium. The others may stay. Damascium leaves their part to them.

Distant Horizons works together with Damascium, and with NeoForge so does Create.

## Install

There is no release yet. Until then, [build the jar](#building) yourself.

1. Install [Fabric](https://fabricmc.net/use/installer/) or [NeoForge](https://neoforged.net/) for Minecraft 1.21.1.
2. Put the jar for it into the `mods` folder, `damascium-fabric-mc1.21.1-….jar` or `damascium-neoforge-mc1.21.1-….jar`. Fabric API is not needed.
3. Take Sodium and Iris out of that folder.

It runs wherever Minecraft does. Graphics cards with OpenGL 4.5, which almost all from 2012 on have, pick the faces to draw themselves. On older ones and on Macs the processor picks them. Shader packs need OpenGL 4.5.

## On a server

Put the same jar into the `mods` folder of a Fabric or NeoForge server. Players need nothing for it, they can join with plain Minecraft.

- **Ticks:** mobs, collisions, hoppers and flowing water ask fewer questions and get the same answers.
- **New land:** it is the same down to the last block, and there sooner.
- **Network:** a chunk that several players get is packed once, away from the thread that runs the world.
- **Distant Horizons:** put it next to Damascium, and the server makes far terrain and sends it to everybody who has Distant Horizons too.

[docs/proof/sending.md](docs/proof/sending.md) explains why every player still gets the same bytes in the same order. Paper and its relatives only load plugins, so Damascium does not run there.

## Settings

*Options → Video Settings* opens the settings of Damascium. The world keeps running next to them, and the time per frame is measured before and after every change.

The page *Speed* holds everything that looks worse than Minecraft in exchange for time. It is all off at first. The presets *Balanced* and *Fastest* set the whole page at once, *Same as Minecraft* puts everything back.

## Shader packs

Put them into the folder `shaderpacks`, as with Iris. *Video Settings → Shader packs* chooses one and opens its settings. A pack chosen in Iris before stays chosen, and its settings are kept. With *Prepare shaders while the game starts*, a new pack is compiled during the next start instead of when a world opens.

If a pack is too slow, lower *Shader resolution* on the page *Speed*. At 65 % the graphics card needs a good 40 % less time, and fine details blur a little.

## Numbers

Time per frame unless it says otherwise, so less is better. Same world, same settings, one launch each, a Quadro T1000 with 4 GB at 1920 × 1080. The 17 mods are Sodium, Lithium, FerriteCore, ImmediatelyFast, ModernFix, EntityCulling, MoreCulling, C2ME and those they are usually installed with ([list](tools/duel/rivals.txt)). `tools/league.sh` repeats the measurement.

<picture>
  <source media="(prefers-color-scheme: dark)" srcset="docs/marke/readme/terrain-dark.svg">
  <img src="docs/marke/readme/terrain-light.svg" width="100%" alt="Time per frame without shader packs, Damascium next to Sodium and 17 mods together. The table below has the same numbers.">
</picture>

<picture>
  <source media="(prefers-color-scheme: dark)" srcset="docs/marke/readme/shaders-dark.svg">
  <img src="docs/marke/readme/shaders-light.svg" width="100%" alt="Time per frame with a shader pack, Damascium next to Iris with Sodium and 17 mods with Iris. The table below has the same numbers.">
</picture>

<!-- numbers from tools/league.py -->
| | Sodium | 17 mods together | Damascium |
| --- | ---: | ---: | ---: |
| Standing in the jungle, 8 chunks | 1.02 ms | 1.03 ms | **0.86 ms** |
| Looking around in the jungle, 8 chunks | **1.08 ms** | 1.09 ms | 1.14 ms |
| Looking around at a cliff, 8 chunks | 0.77 ms | **0.76 ms** | 1.01 ms |
| Flying over the jungle, 8 chunks | **0.89 ms** | 0.90 ms | 1.33 ms |
| Looking around in the jungle, 16 chunks | 2.40 ms | 2.41 ms | **1.70 ms** |
| Below the trees, 16 chunks | 2.12 ms | 2.12 ms | **0.96 ms** |
| Flying over the jungle, 16 chunks | 2.29 ms | 2.83 ms | **1.88 ms** |
| The slowest 1 % of frames while flying | 7.59 ms | 11.3 ms | **4.36 ms** |
| From the mouse to the picture while flying | 6.04 ms | 6.41 ms | **3.27 ms** |
| 240 animals | – | 2.84 ms | **1.90 ms** |
| Storage room with 320 chests, signs and banners | – | **0.72 ms** | 0.83 ms |
| Building all chunks anew, 16 chunks | **0.67 s** | 0.79 s | 0.98 s |
| Game start | 12.1 s | 13.6 s | **8.22 s** |
| Joining a world | 3.71 s | 4.42 s | **2.11 s** |
| A tick with 300 animals, hoppers and redstone | – | 8.65 ms | **6.67 ms** |
| Memory for the world, 16 chunks | 796 MB | 736 MB | **592 MB** |

With a shader pack (Complementary Reimagined, 8 chunks):

| | Iris and Sodium | 17 mods and Iris | Damascium |
| --- | ---: | ---: | ---: |
| Standing in the jungle | 17.8 ms | 18.4 ms | **14.3 ms** |
| Looking around in the jungle | 18.8 ms | 19.6 ms | **14.6 ms** |
| Looking at a cliff | 18.9 ms | 19.0 ms | **18.5 ms** |
| On the ground below the trees | 18.8 ms | 19.6 ms | **14.7 ms** |
| Flying over it | 16.4 ms | 16.8 ms | **13.7 ms** |
| The slowest 1 % of frames while flying | 18.5 ms | 19.0 ms | **16.0 ms** |
| From the mouse to the picture while flying | 49.1 ms | 50.0 ms | **27.1 ms** |
| 240 animals | 17.1 ms | 16.4 ms | **15.4 ms** |
| Standing in the jungle, 854 × 480 | – | 7.22 ms | **6.43 ms** |
| Standing in the jungle, with Distant Horizons | – | 28.8 ms | **25.4 ms** |
| At the coast, with Distant Horizons | – | **26.8 ms** | 28.9 ms |
<!-- end of numbers -->

## If something looks wrong

With a resource pack that brings its own shaders for the terrain, Minecraft draws the terrain, so the pack looks the way it is meant to. *Video Settings → Damascium* tells you if that is the case.

Open *Video Settings → Damascium* and switch off one part after the other. The one that helps tells which mod gets in the way of which part. Please add that to the report, together with `logs/latest.log`.

## Building

`./gradlew -p fabric build` puts the jar into `fabric/build/libs`, the same with `neoforge` for the other one. `tools/playtest.sh` starts the finished jar in a real game and compares the pixels.

## Licence

Everyone may play with Damascium for free, show it and put the unchanged file into modpacks. All other rights are reserved, the [licence](LICENSE) has the details. The part that draws shader packs follows Iris and is under [LGPL-3.0](licenses/LGPL-3.0.txt). Whose work is in here: [docs/CREDITS.md](docs/CREDITS.md). Not an official Minecraft product, and not approved by or associated with Mojang or Microsoft.
