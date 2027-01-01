# Changes

## Next

- Distant land finds the chunks that a world already has on Minecraft 26.4 and 26.4.1 as well. Before, only land showed up that somebody had come to with Damascium.
- A plugin for Paper 26.4.1 gives players with Damascium the distant land of the server. Places can be hidden from it.
- Ships of Sable and Create Aeronautics look right with a shader pack. They were noise or see-through before.
- Blocks of ships no longer end up in the stored distant land.
- With graphics cards of NVIDIA the sky is whole. Large parts of it could be missing with many mods, and stripes flashed up in it. That was the driver, and happened without Damascium as well.
- Machines of Create and other mods with Flywheel no longer disappear 64 blocks away with a shader pack, but only where the world ends.
- Several table cloths of Create coming into sight at once no longer crash the game, which can happen without Damascium as well.

## 0.1.1

- Shader packs work next to NoRisk Client on Minecraft 26.2 and newer. They could stop with an error, and items in hands lost some of their faces.
- A shader pack that stopped because of an error can be switched on again without a new start of the game.

## 0.1.0

The first version, for Minecraft 1.21, 1.21.1, 1.21.11, 26.1.2, 26.2, 26.3, 26.4 and 26.4.1 with Fabric or NeoForge. Take the jar with your version and loader in its name, 1.21 and 1.21.1 share one. There is none for NeoForge 26.4. [What differs between them](https://github.com/RaindanceMC/damascium/blob/master/docs/VERSIONS.md).

- **Faster in one mod.** Damascium draws terrain, mobs, chests, items, text, clouds and rain itself, loads chunks, resources and worlds on all processor cores, and needs less memory. It takes the place of Sodium, Iris, ImmediatelyFast, FerriteCore, ModernFix and Lithium. [The README](https://github.com/RaindanceMC/damascium#numbers) has the measurements.
- **Shader packs** without Iris, prepared while the game starts. Moving a slider of a pack shows at once. One pack comes with it, with 183 settings and profiles from *Fast* to *I bought the whole GPU, I'm gonna use the whole GPU*.
- **Distant land** up to 1024 chunks away, with and without a shader pack, without Distant Horizons. It is off at first.
- **Extras**, all off at first: atmosphere without a shader pack, falling leaves and other small life, bushy leaves, crops with a body, bending capes, zoom, photo mode and more.
- **Servers** get faster with it as well, and players need nothing for that.

Good to know:

- Take Sodium and Iris out of the `mods` folder. The game stops at the start otherwise and says so.
- So far it was only played on graphics cards from NVIDIA and Intel. If you have one from AMD, or a Mac, please [tell us](https://github.com/RaindanceMC/damascium/issues) how it goes.
- Shader packs need a graphics card with OpenGL 4.5, which leaves out Macs.
