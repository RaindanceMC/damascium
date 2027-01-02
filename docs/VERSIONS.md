# Versions of Minecraft

One jar for each version and loader:

| Minecraft | Fabric | NeoForge | built in |
|---|---|---|---|
| 1.21, 1.21.1 | yes, one jar for both | yes, one jar for both | `fabric`, `neoforge` |
| 1.21.11 | yes | yes | `fabric-26`, `neoforge-26` |
| 26.1.2 | yes | yes | `fabric-26`, `neoforge-26` |
| 26.2 | yes | yes | `fabric-26`, `neoforge-26` |
| 26.3 | yes | yes | `fabric-26`, `neoforge-26` |
| 26.4 | yes | no, NeoForge went on to 26.4.1 | `fabric-26` |
| 26.4.1 | yes | yes, a beta of NeoForge | `fabric-26`, `neoforge-26` |

`./gradlew -p fabric-26 build -Pminecraft_version=26.3` builds and tests one of them. Without the version it is the newest.

## What differs for players

All of them have the terrain engine, shader packs and the one that comes with the mod, distant land, land of Distant Horizons with and without a pack, faster rain and snow, the atmosphere, the living world, mobs from resource packs, the extras and the same settings. This is not the same everywhere:

| | 1.21, 1.21.1 | 1.21.11 to 26.4.1 |
|---|---|---|
| Several worlds behind the address of one server | each has distant land of its own | the same. Since 26.4 servers no longer tell them apart, so there two of them share it if they have the same dimensions, heights and place for new players |
| Create | works, on NeoForge | has no version for them |
| Shader packs | OpenGL 4.5 | the same. From 26.2 on Minecraft prefers Vulkan. Damascium takes OpenGL while a pack is on, unless you chose Vulkan yourself |
| Leaving out hidden faces without a pack | OpenGL 4.5 | Vulkan from 26.2 on, OpenGL 4.3 before that |
| New land | faster | faster up to 26.2. From 26.3 on Minecraft makes it with other code, which is left as it is |
| Clouds and moving textures | drawn faster | drawn by Minecraft |
| Memory of the graphics card for each face | 64 bytes | 16 bytes |
| Frames ahead, fast leaves farther away, reach of the rain, vignette | settings of Damascium | settings of Minecraft |

## How the sources are shared

- `fabric` is 1.21.1. `neoforge` builds the same sources and brings its own `platform`.
- `fabric-26` is the newest version. It takes each class of `fabric` that needs no change, by the lists in [`sources.gradle`](../fabric-26/sources.gradle) and [`newer.txt`](../fabric-26/newer.txt), where the second one has the new names of what Minecraft renamed. A class that had to change stands in `fabric-26/src`.
- `fabric-26/older/<version>` has what differs in an older version, with the same paths as in `src`. It lies on top of the next newer one, so 26.2 takes from 26.3 what still fits.
  - `renamed.txt` lists names that were different then, `gone.txt` classes that have nothing to do there.
  - `Version` and `Game` collect what differs by a line or two, so no large class needs a copy for it.
- `neoforge-26` lays its own files on top of all that, again with `older/<version>`. What the loader does differently is in few classes: `platform.Additions`, `platform.View`, `platform.GameFiles`, and `engine.Lighting` for its own light.

- `paper` is the plugin for servers with Paper, for the newest version only. It takes the classes of far terrain that need no screen from `fabric` and `fabric-26`, and their tests, which run with the classes of Paper there. `HorizonServer` is its own, since Paper has no mixins. `./gradlew -p paper live` starts a real server and lets players join.

When a new version comes, `src` moves to it, and what it changes goes into a folder for the version before.

| | what `older` has for it |
|---|---|
| 26.4 | nothing in the jar, the tests open the graphics card with one option more |
| 26.3 | corners are attributes instead of a buffer, tints are whole numbers, biomes come in blocks of 4 × 4 × 4 |
| 26.2 | Mojang's graphics API has its old names there, and transparency has an order |
| 26.1.2 | only OpenGL, with depth from near to far. `vulkan` is the same small interface on OpenGL there |
| 1.21.11 | Java 21, a game with obfuscated names, blocks that choose their layer instead of faces |

## How it draws from 26.2 on

Minecraft has a graphics API of its own there, with Vulkan or OpenGL behind it. Damascium draws with it, and Minecraft's shaders still color every pixel of the terrain, so fog, light and transparency stay the game's. Only finding out what is hidden needs more than the API offers. That part speaks Vulkan itself, between two of the game's passes. Shader packs are written for OpenGL and are drawn with it.

[proof/older.md](proof/older.md) explains why the picture is Minecraft's on each of them, and [PROOF.md](PROOF.md) why nothing visible is left out.
