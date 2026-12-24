# Credits

Damascium has [its own licence](../LICENSE): all rights reserved, free to use. It contains or adapts work of others, which stays under theirs:

| What | Whose | Licence | Where |
| --- | --- | --- | --- |
| Plus Jakarta Sans, cut down to Latin letters | Copyright 2020 The Plus Jakarta Sans Project Authors | [OFL 1.1](../fabric/src/main/resources/META-INF/licenses/PlusJakartaSans-OFL.txt) | `assets/damascium/ui/text.ttf`, `strong.ttf` |
| Lucide icons | Lucide Contributors, parts by Cole Bemis (Feather) | [ISC, parts MIT](../fabric/src/main/resources/META-INF/licenses/Lucide-ISC.txt) | `assets/damascium/ui/icons.ttf` |
| Equal corners of baked faces exist once, a number instead of a lock per list of blocks | [FerriteCore](https://github.com/malte0811/FerriteCore) | [MIT](../fabric/src/main/resources/META-INF/licenses/FerriteCore-MIT.txt) | `memory/QuadPool`, `memory/OneAtATime` |
| How shader packs are read and drawn: order of the passes, which program draws what, uniforms, horizon, hand, portal, far terrain of Distant Horizons | [Iris](https://github.com/IrisShaders/Iris) contributors | [LGPL-3.0](../licenses/LGPL-3.0.txt) | packages `shaders`, `shading` and `mixin/shading`, each class says what it took |
| MixinExtras, a library inside the jar for NeoForge | [LlamaLad7](https://github.com/LlamaLad7/MixinExtras) | MIT, in the library | `META-INF/jarjar` |

Ideas came from others, too, with code of our own:

- **ModernFix** (embeddedt, LGPL-3.0): walls share their shapes.
- **OptiFine** (sp614x): the format in which resource packs bring models and animations for mobs, from its public documentation. **Fresh Animations** (FreshLX) is the pack it was tried with, and is not part of the mod.
- **Lithium** (CaffeineMC, LGPL-3.0): skipping whole sections in block collisions, looking up entity sections directly, counting entities others can collide with by class, storage columns for places of villagers, flat lists of behaviors, a shape of its own for full blocks, cheaper counting and packing of sections.
