<h1><img src="docs/marke/readme/banner.svg" width="100%" alt="Damascium"></h1>

Damascium makes Minecraft run faster and leaves the picture as it is. It is one mod instead of the usual pile of them, for Minecraft 1.21 to 26.4.1 with Fabric or NeoForge ([which versions](docs/VERSIONS.md)).

<picture>
  <source media="(prefers-reduced-motion: reduce)" srcset="docs/marke/readme/reveal-still.webp">
  <img src="docs/marke/readme/reveal.webp" width="100%" alt="A jungle as the player sees it. The camera then leaves the player, and only what was drawn for that view stays: the front of the nearest trees and hills. The rest of the world appears in grey.">
</picture>

What you see, and all that is drawn for it. The grey rest of the world is loaded and stays out, because from where you stand it is hidden.

## What it does

- **Terrain:** the graphics card works out itself which faces you can see and draws only those. In a forest that is about a quarter of them.
- **Chunks:** several processor cores build them, those you are looking at first.
- **Loading:** models, shaders and most of the code are ready before they are needed. So worlds open sooner, and the picture hangs less when you open a window or meet a mob for the first time.
- **Mobs, items and chests:** what looks alike is drawn at once instead of one by one.
- **Rain and snow:** only the drops themselves are drawn, which takes about a quarter of the time.
- **Distant land:** the world goes on behind the render distance, up to 1024 chunks away, without another mod.
- **Shader packs:** it loads them itself, and brings one.
- **Atmosphere:** sunlight, mirroring water, wind in the plants and northern lights also work without a pack, for about 1 ms per frame on a Quadro T1000.
- **Memory:** blocks share what is the same about them. If you play alone, the world is in memory once instead of twice.
- **Screens:** a loading screen of its own, and video settings that show how long a frame takes while you change them. A title screen and world screens are there too, switched off until you want them.

The picture stays the one Minecraft draws. [docs/PROOF.md](docs/PROOF.md) explains why nothing visible is ever left out, and the startup test counts the pixels.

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
| | Minecraft | Sodium | Sodium and Sodium Extra | 17 mods together | Damascium |
| --- | ---: | ---: | ---: | ---: | ---: |
| Standing in the jungle, 8 chunks | 1.66 ms | 1.02 ms | 1.08 ms | 1.03 ms | **0.64 ms** |
| Looking around in the jungle, 8 chunks | 1.79 ms | 1.08 ms | 1.15 ms | 1.09 ms | **0.94 ms** |
| Looking around at a cliff, 8 chunks | 1.14 ms | 0.78 ms | 0.81 ms | 0.76 ms | **0.72 ms** |
| Flying over the jungle, 8 chunks | 1.68 ms | 0.89 ms | 0.95 ms | 0.87 ms | **0.78 ms** |
| Looking around in the jungle, 16 chunks | 3.96 ms | 2.39 ms | 2.57 ms | 2.40 ms | **1.49 ms** |
| Below the trees, 16 chunks | 3.64 ms | 2.14 ms | 2.28 ms | 2.12 ms | **0.75 ms** |
| Flying over the jungle, 16 chunks | 4.42 ms | 2.22 ms | 2.39 ms | 2.17 ms | **1.62 ms** |
| The slowest 1 % of frames while flying | 14.8 ms | 4.59 ms | 5.68 ms | 2.82 ms | **2.47 ms** |
| From the mouse to the picture while flying | 10.4 ms | 6.01 ms | 6.33 ms | 6.16 ms | **3.23 ms** |
| 240 animals | 5.27 ms | 8.36 ms | 8.35 ms | 2.72 ms | **1.76 ms** |
| Storage room with 320 chests, signs and banners | 2.06 ms | 1.81 ms | 1.90 ms | 0.72 ms | **0.48 ms** |
| Building the chunks in view anew, 16 chunks | – | 1.08 s | 0.55 s | 2.05 s | **0.12 s** |
| Until those behind you are built too | 1.64 s | 1.36 s | 0.84 s | 2.05 s | **0.52 s** |
| Game start | 11.9 s | 12.3 s | 12.4 s | 14.0 s | **8.26 s** |
| Joining a world | 4.12 s | 3.67 s | 3.74 s | 4.45 s | **2.10 s** |
| A tick with 300 animals, hoppers and redstone | 12.0 ms | 11.3 ms | 10.9 ms | 7.64 ms | **5.64 ms** |
| Memory for the world, 16 chunks | 800 MB | 790 MB | 786 MB | 740 MB | **452 MB** |

With a shader pack (Complementary Reimagined, 8 chunks):

| | Iris and Sodium | 17 mods and Iris | Damascium |
| --- | ---: | ---: | ---: |
| Standing in the jungle | 17.9 ms | 18.5 ms | **13.6 ms** |
| Looking around in the jungle | 18.8 ms | 19.6 ms | **13.9 ms** |
| Looking at a cliff | 19.0 ms | 19.0 ms | **17.8 ms** |
| On the ground below the trees | 18.9 ms | 19.9 ms | **13.8 ms** |
| Flying over it | 16.6 ms | 16.9 ms | **12.8 ms** |
| The slowest 1 % of frames while flying | 18.6 ms | 19.4 ms | **15.6 ms** |
| From the mouse to the picture while flying | 49.6 ms | 50.6 ms | **20.8 ms** |
| 240 animals | 17.2 ms | 16.3 ms | **14.4 ms** |
| Standing in the jungle, with colored light | 24.6 ms | 25.7 ms | **18.0 ms** |
| On the ground below the trees, with colored light | 26.0 ms | 27.6 ms | **18.3 ms** |
| Standing in the jungle, with Distant Horizons | – | 34.2 ms | **22.4 ms** |
| At the coast, with Distant Horizons | – | 32.8 ms | **27.7 ms** |
<!-- end of numbers -->

Each number is the better of two passes, and for building chunks the average of four places. Where there is a dash, nobody has measured. With Distant Horizons, all of the far terrain was there before anybody was measured.

### Distant land

<img src="docs/marke/readme/distant.webp" width="100%" alt="The same place with 8 chunks. On the left the world ends in fog behind a few trees, on the right it goes on with a lake, rivers, a savanna, a village of red roofs and the sea at the horizon.">

Both halves are the same view with a render distance of 8 chunks, on the right with *Distant land*.

8 chunks around the player and 128 chunks of distant land behind them, on another card: an RTX 2000 Ada with 16 GB, at 1920 × 1080. The others have Distant Horizons 3.4.1 with its own settings for that. All land was there before anybody was measured.

| | Sodium and Distant Horizons | 17 mods and Distant Horizons | Damascium |
| --- | ---: | ---: | ---: |
| Standing in the jungle | 4.97 ms | 4.88 ms | **1.25 ms** |
| Looking around in the jungle | 5.28 ms | 5.20 ms | **1.43 ms** |
| At the coast | 3.68 ms | 3.61 ms | **1.72 ms** |
| Looking around at a cliff | 3.41 ms | 3.32 ms | **1.94 ms** |
| On the ground below the trees | 4.93 ms | 4.87 ms | **0.88 ms** |
| Flying over the jungle | 4.99 ms | 4.99 ms | **2.10 ms** |
| The slowest 1 % of frames while flying | 5.90 ms | 6.04 ms | **3.75 ms** |

With Complementary Reimagined, the others with Iris:

| | Sodium and Distant Horizons | 17 mods and Distant Horizons | Damascium |
| --- | ---: | ---: | ---: |
| Standing in the jungle | 10.1 ms | 12.0 ms | **7.94 ms** |
| Looking around in the jungle | 10.4 ms | 12.7 ms | **8.03 ms** |
| At the coast | 10.2 ms | 11.2 ms | **9.54 ms** |
| Looking around at a cliff | 11.8 ms | 12.5 ms | **10.9 ms** |
| On the ground below the trees | 10.4 ms | 12.1 ms | **7.26 ms** |
| Flying over the jungle | 9.92 ms | 11.8 ms | **8.75 ms** |
| The slowest 1 % of frames while flying | 11.1 ms | 13.6 ms | **10.8 ms** |

### Minecraft 26.4.1

[Honeydusk](https://github.com/exocutor/honeydusk) draws waving plants, soft shadows and reflections in water without a shader pack. It only exists for the newest versions of Minecraft, so this is a race of its own: Honeydusk 1.2.0 as it comes, and once more with all of its effects turned off.

<!-- newest Minecraft, from tools/league.py -->
| | Minecraft | Sodium | Honeydusk | Honeydusk without effects | Damascium |
| --- | ---: | ---: | ---: | ---: | ---: |
| Standing in the jungle, 8 chunks | 1.68 ms | 1.47 ms | 1.65 ms | 1.38 ms | **0.94 ms** |
| Looking around in the jungle, 8 chunks | 1.70 ms | 1.51 ms | 1.69 ms | 1.32 ms | **1.20 ms** |
| At the coast, 8 chunks | 1.13 ms | 1.02 ms | 1.49 ms | 1.11 ms | **0.92 ms** |
| Flying over the jungle, 8 chunks | 1.31 ms | 1.14 ms | 1.36 ms | **1.04 ms** | 1.07 ms |
| Looking around in the jungle, 16 chunks | 2.98 ms | 2.72 ms | 2.44 ms | 2.06 ms | **1.79 ms** |
| Below the trees, 16 chunks | 2.90 ms | 2.50 ms | 2.29 ms | 1.93 ms | **1.36 ms** |
| Flying over the jungle, 16 chunks | 2.53 ms | 2.31 ms | 2.27 ms | 1.92 ms | **1.73 ms** |
| The slowest 1 % of frames while flying | 5.51 ms | 5.09 ms | 7.90 ms | 7.29 ms | **2.86 ms** |
| Looking around in the jungle, 32 chunks | 4.29 ms | 5.00 ms | 3.67 ms | 3.21 ms | **2.52 ms** |
| Looking around at a cliff, 32 chunks | 4.42 ms | 4.44 ms | 4.56 ms | 4.17 ms | **3.62 ms** |
| Flying over the jungle, 32 chunks | 5.83 ms | 6.08 ms | 5.90 ms | 5.54 ms | **3.44 ms** |
| Game start | 14.6 s | 15.1 s | 15.2 s | 14.5 s | **11.1 s** |
| Joining a world | 3.23 s | 3.37 s | 3.56 s | 3.26 s | **2.24 s** |
| Memory for the world, 16 chunks | 806 MB | 834 MB | 848 MB | 854 MB | **620 MB** |
| Memory of the graphics card, 16 chunks | 454 MB | 638 MB | 407 MB | 390 MB | **274 MB** |
<!-- end of newest Minecraft -->

Measured on 28 December 2026 on the Quadro T1000 from above, the better of two launches each. Everybody drew with Vulkan, which Minecraft takes by itself there. Flying at 8 chunks is the one place where Damascium is not ahead: Honeydusk without effects needs 3 % less time for a frame. The slowest frames are shorter with Damascium, 1.66 ms against 2.28 ms.

## Shader packs

<img src="docs/marke/readme/shaders.webp" width="100%" alt="Early morning by the sea with the shader pack Complementary Reimagined: low sun behind clouds, mist over the water, long shadows of trees on the grass.">

Put them into the folder `shaderpacks`, as with Iris, or drop them onto the open settings. *Video Settings → Shader packs* chooses one and opens its settings, which can be saved to a file and loaded again. A pack chosen in Iris before stays chosen, and its settings are kept. [23 packs were tried](docs/COMPATIBILITY.md#shader-packs). Most sliders of a pack show at once: 216 of the 305 settings of Complementary Reimagined follow the mouse within a few frames, the others take a second.

The graphics driver has to compile the shaders of a pack once. Damascium has it done while the game starts and while you are in the main menu, seven seconds for Complementary Reimagined, and keeps the result for the next starts until there is a new driver. *Prepare more packs* does the same for packs that are not chosen. Switching to a prepared pack in a world then takes half a second. Iris needs 1.5 to 1.8 seconds for it.

Caves stay dark. Everything that stands between them and the sun is on the shadow map, whether anybody has seen it yet or not. With Iris and Sodium those parts are missing, and after a teleport the sun shines into a city deep below the ground.

Three keys help while playing: `K` switches the pack off and on, `R` reads it again, `O` opens the list. If your monitor is set to DCI-P3, Display P3, Rec. 2020 or Adobe RGB, say so there, and the colors come out as the pack means them.

If a pack is too slow, lower *Shader resolution* below the list of packs. At 65 % the graphics card needs a good 40 % less time, and fine details blur a little.

### The one that comes with it

<img src="docs/marke/readme/own.webp" width="100%" alt="Sunrise over a bay with the shader pack of Damascium: golden haze between the hills, block clouds lit from below, and the first light on the waves.">

<p>
  <img src="docs/marke/readme/own-water.webp" width="49.5%" alt="A shore at noon. Light dances on the sand below the clear, blue-green water, and foam lies along the edge.">
  <img src="docs/marke/readme/own-night.webp" width="49.5%" alt="The same shore at night, below stars and wide green and violet northern lights.">
</p>

*Damascium* is in the list without a download. It has soft, warm light, a sky whose colors were measured at fifteen times of the day, block clouds that throw shadows, waves that roll like a real sea and break into foam, northern lights, morning mist, puddles that dry after the rain and a rainbow above them. Lamps shine in their own colors. It reads the normal and specular maps of resource packs, and distant land belongs to it like everything nearby.

It is made for speed. On a hill with 128 chunks of distant land, a frame takes 9 ms on the Quadro T1000 at 1920 × 1080, and 21 ms with Complementary Reimagined. The profile *Fast* at a shader resolution of 65 % takes 5 ms, and puts together a sharp picture out of several.

Nearly everything about it can be set, from the height of the waves to how often there are northern lights: 183 settings, with the important ones in front. Two profiles go the other way. *Rays* follows the light through the blocks around you, from the sun, from lamps and in mirrors. The last one is called *I bought the whole GPU, I'm gonna use the whole GPU*, and means it. The T1000 needs 0.4 s for one frame of it.

Its water does not show the lines of the texture at first. *Water texture* brings them back.

Whoever makes shader packs can use what it is built on, [docs/PACKS.md](docs/PACKS.md) explains it.

## Settings

*Options → Video Settings* opens the settings of Damascium. So does the list of mods in NeoForge, and in Fabric that of [Mod Menu](https://modrinth.com/mod/modmenu). On the right is a window: in the main menu onto a small landscape, in a world onto the place where you are. Every change shows there at once, shader packs included. What the window looks out on is up to you, on the page *Damascium*. Only in a world with a shader pack it is always the place where you are.

<img src="docs/marke/readme/settings.webp" width="100%" alt="The settings on the left, a window made of Minecraft's glass on the right. Behind it a hut by a river, animals, mountains and clouds. Next to the mouse, bars show how good a value looks and what it costs.">

A render distance of up to 128 chunks works in your own worlds and on servers that have Damascium too. If it does not fit onto the graphics card, Damascium shows less of the world and says so in the log. If other programs have filled the card, distant land gets coarser until there is room again.

*Distant land* goes on from there, up to 1024 chunks away: everything you have seen, and in your own worlds everything that is stored, in a simpler form the farther it is away. It is off at first. No edge is more than a few pixels from where it belongs, [and that is proven](docs/proof/horizon.md). Shader packs draw it as well, also those that have never heard of Distant Horizons. In your own worlds, places where nobody has been are there within seconds as a sketch, with their real heights, waters and biomes. *Unexplored land* also has the world make them. Those are real chunks, so the world takes more room on the disk, about 400 MB for 128 chunks in all directions. What *Distant land* itself has to remember takes another 160 MB for those, and it never touches the last gigabyte of the disk.

Bars next to the mouse show how good a value looks and what it costs. [The costs are measured](docs/LOAD.md). In a world the time per frame before and after a change stands below the list.

At first everything looks as in Minecraft. The pages on top have what most people want to change, those under *Advanced* have the rest.

| Page | What it sets |
| --- | --- |
| Distance | chunks, up to 128, simulation, mobs, clouds |
| Distant land | how far and how fine, unexplored land, haze and where it begins, shadows, reflections |
| Quality | presets, graphics, leaves, soft light, particles, moving textures |
| Shader packs | see above |
| Atmosphere | what shader packs are loved for, without one: warm sunlight and cloud shadows, haze towards the sun, light that you carry, water that mirrors, waves, a sea that glows at night, wind in the plants, bloom, northern lights. Off at first, *Soft* and *Full* set all of it at once |
| Living world | falling leaves that lie on the ground and swim, fireflies, sparks, drifting sand, motes that portals draw in, rain in gusts with drops from the roofs, splashes and waves, mist at waterfalls, pieces of broken blocks, doors that swing and lanterns that sway. Off at first, each by itself or all at once |
| Display | window, VSync, also adaptive, frame rate, brightness, interface, frame rate and coordinates in a corner |
| Extras | bushy leaves, denser crops, carrots and other roots with a real body, dense petals, fluffy wool and carpets, flames that do not hide the view when you burn, redstone that says how strong it is and which way things go, Christmas chests on any day, animated mobs from resource packs like Fresh Animations, hair and jackets with depth, capes like cloth, chests that open smoothly, a camera that leans into turns, zoom, night eyes, what you look at, how long gear and effects last, pictures of maps and shulker boxes, seven crosshairs, a chat that slides in and remembers up to 4,000 lines. A button measures what each of them costs on your computer |
| Damascium | screens, the window next to the settings |
| Advanced | how each part of the sky looks, every texture that moves and every kind of particle by itself, item frames, beacon beams, names, colors of distant land, which messages pop up, threads, each part of the mod |

The presets on *Quality* are named after the computer they are made for:

| Preset | What you get |
| --- | --- |
| Potato | The performance mode. No grass, clouds, rain, particles or moving textures, 6 chunks. Everything you need to play stays |
| Toaster | Fast graphics, solid leaves, 8 chunks |
| Integrated graphics | Fancy graphics with fast leaves farther away, 10 chunks |
| Dedicated graphics | Better than Minecraft: warm sunlight, mirroring water, plants in the wind, 16 chunks and land up to 64 |
| Same as Minecraft | What a new installation has |

*Your own mix* is kept while you try them and comes back with one click.

`F7` opens the photo mode: the world stands still, the camera flies, and the picture is saved larger than the window. `F8` switches all extras off and on again, `N` the night eyes, `F9` writes on redstone, and `Z` zooms as long as you hold it.

Two resource packs go well with it. [Fresh Animations](https://modrinth.com/resourcepack/fresh-animations) moves the mobs, and Damascium plays it without another mod. [Dark Coffee GUI](https://modrinth.com/resourcepack/dark-coffe-gui) makes the menus dark and warm. Both belong to their authors and are not part of the mod.

<img src="docs/marke/readme/loading.webp" width="100%" alt="The loading screen: red lines like in Damascus steel, brightest where the game is being loaded, with the white D of Damascium in the middle.">

The loading screen. Every step of loading is a blow on the steel, and it glows where one just landed.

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

Distant Horizons works together with Damascium, with and without a shader pack. Create does with NeoForge 1.21.1. [Which other mods were tried](docs/COMPATIBILITY.md) has a list of its own.

## Install

The jars are at the [newest release](https://github.com/RaindanceMC/damascium/releases/latest).

1. Install [Fabric](https://fabricmc.net/use/installer/) or [NeoForge](https://neoforged.net/) for Minecraft 1.21, 1.21.1, 1.21.11, 26.1.2, 26.2, 26.3, 26.4 (only Fabric) or 26.4.1.
2. Put the jar for it into the `mods` folder. Its name says the loader and the version, like `damascium-fabric-mc26.4.1-….jar`. The one for 1.21.1 also fits 1.21, and Fabric API is not needed.
3. Take Sodium and Iris out of that folder.

It runs wherever Minecraft does. Graphics cards with OpenGL 4.5, which almost all from 2012 on have, pick the faces to draw themselves. On older ones and on Macs the processor picks them. Shader packs need OpenGL 4.5. So far it was only played on cards from NVIDIA and Intel. If you have one from AMD, or a Mac, please [tell us](https://github.com/RaindanceMC/damascium/issues) how it goes.

## On a server

Put the same jar into the `mods` folder of a Fabric or NeoForge server. Players need nothing for it, they can join with plain Minecraft.

- **Ticks:** mobs, collisions, hoppers and flowing water ask fewer questions and get the same answers.
- **New land:** it is the same down to the last block, and there sooner.
- **Network:** a chunk that several players get is packed once, away from the thread that runs the world.
- **Distance:** `view-distance` in `server.properties` may go up to 128. Players with Damascium see that far, all others up to 32 chunks as before. On flat land one player at 128 chunks took 1.7 GB of memory, hills take more. Next to C2ME it stays at 32.
- **Distant land:** the server makes it from its worlds and sends it to players with Damascium who have it on, also of places where they have never been. `sendsHorizon=false` in `config/damascium.properties` turns that off.
- **Distant Horizons:** put it next to Damascium, and the server makes far terrain and sends it to everybody who has Distant Horizons too.

[docs/proof/sending.md](docs/proof/sending.md) explains why every player still gets the same bytes in the same order. Paper only loads plugins, so there the mod does not run, but distant land works with the plugin below.

### On Paper

Put `damascium-paper-mc26.4.1-….jar` into the `plugins` folder of a server with Paper 26.4.1. Players with Damascium who have distant land on then see the whole world of the server, also places where they have never been. Everybody else sees the game exactly as before.

- It reads the files of the world on threads of its own, and again whenever the server has written to them. What somebody builds can be seen from far away a few minutes later.
- `distance`, distances for single worlds and `kilobytes-per-second` for each player are in `plugins/Damascium/config.yml`. Without the permission `damascium.distantland` a player gets nothing.
- `/damascium hide <name> <radius>` hides what is around you. There is a gap in the distant land instead, so others can tell that something is hidden there, but not what. `/damascium unhide <name>` and `/damascium hidden` are for the same, `/damascium` shows how far the server is.
- It makes no new land. Chunks that nobody has ever generated stay empty.
- The server calls itself "Paper with Damascium" on the debug screen of players who ask for distant land. Others with Fabric or NeoForge may see that for 15 seconds after joining, and players without mods never. Whoever switches distant land on later has to join once more.

## If something looks wrong

With a resource pack that brings its own shaders for the terrain, Minecraft draws the terrain, so the pack looks the way it is meant to. *Video Settings → Damascium* tells you if that is the case.

Open *Video Settings → Damascium* and switch off one part after the other. The one that helps tells which mod gets in the way of which part. Then [tell us about it](https://github.com/RaindanceMC/damascium/issues/new?template=problem.yml), together with `logs/latest.log`. If the game stopped, take the newest file from `crash-reports`. It has a few lines about Damascium: the version, which settings you have changed, the shader pack and how the terrain is drawn.

## Building

`./gradlew build` tests everything for 1.21.1 and puts the jars into `fabric/build/libs` and `neoforge/build/libs`, `./gradlew -p fabric build` does the same for one of them. `./gradlew -p fabric-26 build -Pminecraft_version=26.3` builds a newer version, `neoforge-26` the same for NeoForge. `tools/playtest.sh` starts the finished jar in a real game and compares the pixels.

What each part of the code does and where to look first is in [`package-info.java`](fabric/src/main/java/de/raindancer118/damascium/package-info.java), one for each package. `neoforge` builds the same sources and only brings its own [`platform`](neoforge/src/main/java/de/raindancer118/damascium/platform).

## Licence

Everyone may play with Damascium for free, show it and put the unchanged file into modpacks. All other rights are reserved. Building an alternative with its code is not allowed, and neither is any use of the code by AI agents or for training models. The [licence](LICENSE) has the details, and [AGENTS.md](AGENTS.md) explains it to the agents. The part that draws shader packs follows Iris and is under [LGPL-3.0](licenses/LGPL-3.0.txt). Whose work is in here: [docs/CREDITS.md](docs/CREDITS.md). Not an official Minecraft product, and not approved by or associated with Mojang or Microsoft.
