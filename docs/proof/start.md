# Why a faster start changes nothing

Everything here either leaves out work whose result is known already, or does it at another time or on another thread. For each part: what is
claimed, why it holds, what checks it.

`tools/duel.sh a damascium -Dduel.reload=3` lists what all 26,000 block states, all items and all letters look like, four times with changing resource
packs. The lists of two launches, one of them with `-Ddamascium.off=start,memory.ModelBakery,memory.SimpleBakedModel`, have to be equal in every byte.

## Theorem 1: the late DataFixer

*`LateFixer` returns what Minecraft's DataFixer returns, for every type, input and pair of versions.*

`DataFixerUpper.update(type, input, version, newVersion)` consists of one `if (version < newVersion)` and returns `input` otherwise. `LateFixer` asks the same
question first. If the answer is yes, it calls the real one, which is built by the same call as in Minecraft, only later. Building reads nothing that changes
after the start: it is made of constants of `DataFixers`. `getSchema` always goes to the real one. Building happens under a lock, so it happens once.

On 26.x the same call also builds the `FileFixerUpper`, which moves the files of older worlds. `LateFileFixer` hands everything to the real one, except the question whether a world of version `v` needs it. Minecraft
answers `f(v) < latest`, where `f` is `v` or 0 and grows with `v`. For today's version the answer is no (`LateFixersTest`), so it is no for every later one, too, and only older ones need the real one.

`DataFixers.optimize` only fills caches in advance. Whoever has a world of an older version gets that in the background once the title screen is there.

Lost: warnings in the log about entities without a data fixer, which are meant for the developers of Minecraft. The first chunk, player or structure of an older
version waits for the build (0.7 s) if it comes before the background is done.

Checked by `LateFixerTest`.

## Theorem 2: which sides carry something

*`Sturdy.of(state)` has the bit of side `s` and type `t` exactly if `t.isSupporting(state, EmptyBlockGetter, 0, s)`.*

The three types ask the state for nothing but `getBlockSupportShape` and are functions of its result `S` and of `s`: the full type looks at the face shape of `S`, the
other two join it with a constant. Shapes do not change. So equal `S` have equal answers, and `ShapePool.intern` replaces a shape only by one with the same cells and
coordinates. A state that is asked for the same shape again gets the bits worked out for the first one.

Checked by `SturdyTest` for every state of the game, all sides and types. Forgotten after `Blocks.rebuildCache`, on 26.x once the game is there, so nothing outlives the caches it was made for.

## Theorem 3: other time, same result

*Strongholds.* `generateRingPositions` draws all random numbers itself and hands over tasks that each have their own random source, made before (`fork`), and read only the biome source
and the tags of biomes. Tags only change with `/reload`, and only if a data pack was changed in the meantime. In the first ten seconds of a world it can then happen that a stronghold is searched for with the new tags already, as it
is with the next start of that world anyway.
So neither order nor thread nor time change a position. The only reader is `getRingPositionsFor`, which waits for the futures. Before it waits, `hurry` gives everything that is
left to Minecraft's own workers. A task is taken from the queue exactly once, by the slow thread or by `hurry`, and none is added to the queue after `hurried` is set, because both happen under the lock.

*Climate tree.* `RTree.create` is a function of the list, which is immutable. `findValueIndex` is the only reader and waits for it.

*Fonts.* `selectProviders` is a function of the providers and the options, plus the list of equally wide letters it fills. It runs on the thread that has just loaded the providers of
that font, with the same code. The render thread takes the result only if the providers are the same objects and the options are equal, and does it itself otherwise. Only the four
providers of Minecraft that merely look something up take part.

*Classes.* Java loads and checks a class at any time before its first use. Its code first runs when it is used first (JLS 12.4.1), and `Class.forName(name, false, loader)` is not a use.

That loading ahead cannot freeze the start needs an argument of its own. Whoever loads a class holds the lock of its name and may wait for the lock of the mixin transformer. For a circle, somebody has to hold the transformer and
wait for a name a helper holds, which is a class of Minecraft or anything such a class extends or mentions, libraries included. So helpers only start if nobody loads such a class while holding the transformer. Who could:

- Mixin and ASM. The loader gets both, and everything they use, from the class loader above, where nobody ever waits for the transformer.
- MixinExtras. It uses only itself, Mixin and ASM. The part of it that classes of the game mention, `Operation` and the `Local...Ref`s, and what it needed in our launches is loaded before the first helper starts.
- Plugins of mods. While the transformer changes a class, Mixin calls `preApply` and `postApply` of a plugin and nothing else. All other methods run while the configs are prepared, before `Main.main` and so before any helper. `Guests` reads
  the bytecode of every plugin: both methods have to be in the class itself and consist of one `return`. Fabric API's only plugin is like that.
- Damascium's own plugin. It hangs `Foreign.Finished` into the transformer, which looks at finished classes with `Foreign`, its record `Change`, Java, ASM and Mixin. `onLoad` has all of them loaded, long before any helper. `ForeignTest` writes down what is loaded after that.
- Other classes a config can name (`refmapWrapper`, `injectionPoints`, `dynamicSelectors`, the plugin of a `parent`), and extensions somebody has hung into the transformer. `Guests` and `Transformer` look for them.

If any mod has something else than that, or something that cannot be read, there are no helpers and the game loads its classes as it does without Damascium. The lists only exist for Fabric, on NeoForge nobody helps at all.
Not looked for, because it would mean reading every mixin of every mod: an `@At` that names a class of its own instead of one of Mixin's kinds.

*Names.* The loader sets its table of names up when somebody asks for it first. After `Leftovers.forgetNames` (Fabric only, NeoForge has no such table) it is in the state it was in before that.

Checked by `UnhurriedTest`, `ClassListTest`, `GuestsTest`.

## Theorem 4: packed letters

*`Glyphs.get(c)` has the same borders, width and 16 lines as the letter Minecraft has read, and exists for the same `c`.*

A line of width 8, 16, 24 or 32 comes from Minecraft left aligned in 32 bits. For 8 and 16 bits, `Glyphs.of` checks that the rest is zero, so shifting it to the right and back loses nothing. For 24 and 32
bits it is kept whole. Borders are checked to fit into a byte. If anything does not fit, everything stays as Minecraft made it.

Checked by `GlyphsTest` on random letters of all widths.

## Theorem 5: shared faces

*Every list of faces of every model has the same number of faces in the same order, and each has the same corners, tint, side, sprite, shade and, on NeoForge, smooth or flat light.*

A face is replaced only by one that is equal in all of these, compared in full and not by hash. Faces of other classes stay. Lists are replaced by ones with the same elements. Nobody writes to
`BakedQuad.vertices` after baking: `FaceBakery` fills the array before the face exists, and the readers (`VertexConsumer.putBulkData`, `ModelBlockRenderer`, Damascium's own `Baked` and `MeshSink`) only read. The pool lives as long as
`bakeModels`, so a resource reload starts with an empty one. A mod that writes into the
corners of a finished model would change all equal faces with it, as it does with FerriteCore.

Checked by `QuadPoolTest`.

## Theorem 6: parts and parents once per model

*Loading the parts of a model and resolving its parents a second time does nothing.*

`getModel` puts every model it was asked for into `unbakedCache` and takes nothing out, so afterwards each part of the model is there and `getModel` returns at once. `BlockModel.resolveParents` ends at the
first model whose parent is set, which after the first time is the model itself, and does the same for its overrides. `MultiVariant` and `MultiPart` pass the call on to these. The first times come in the same order as before.

## Theorem 7: walls

`WallBlock.makeShapes` uses its six numbers and the values of the wall properties of a state, nothing else. The key holds the numbers and the properties, and `getPossibleStates` lists equal properties in the
same order. Checked by `WallsTest` for every wall. The idea is ModernFix'.

## Theorem 8: one at a time

*`OneAtATime` lets a thread in, makes it wait or lets it crash exactly where `ThreadingDetector` does.*

A detector that nobody has collided on yet is either free or taken, everything else in it is as new. The number says which of the two. `acquire` on a free one and `release` on a taken one only switch between them,
in one atomic step, as the semaphore does. In all other cases a new detector is made, locked once if the number says taken, and put in place by a compare and set that fails if the number
has changed meanwhile, in which case it starts over. So the detector is in the state Minecraft's would be in at that moment, and from then on everything goes through it. It does not matter
that another thread locked it, a semaphore does not know its owner.

Checked by `OneAtATimeTest`: both threads get the same crash with the stacks of both, and in 3000 races nobody gets in unnoticed.

`PalettedContainer.Configuration` is a record of a palette type and a number of bits and never changes, so equal ones can be the same object. The same goes for
`ZeroBitStorage`, whose only field is its size and whose `copy` already hands out the object itself.

## Theorem 9: shared shapes

*Every shape a block state keeps answers every question as before, and is `Shapes.empty()` or `Shapes.block()` exactly if it was.*

`ShapePool.intern` replaces a shape by another one only if both are of the same class and have the same grid, bounds, filled cells and coordinates, bit for bit. For `ArrayVoxelShape` and `CubeVoxelShape` over a
`BitSetDiscreteVoxelShape` that is all there is, their methods read nothing else. Classes that extend one of these are others. A `SliceShape` is a function of the shape it is cut from, the axis and the place, and gets replaced if those are the same. Other classes stay as they are.
Nobody fills a cell after a shape is made. The faces a shape remembers about itself follow from it.

What is left is who compares by identity. Minecraft does so only with the two constants (`Entity`, `BlockCollisions`, `Block.shouldRenderFace`, `FlowingFluid`, `ClimbOnTopOfPowderSnowGoal`), so these two never enter the pool, neither as
the replaced nor as the replacement, and an equal shape that is not one of them does not become one.

`BlockCaches` shares what a state keeps next to its shapes. Its keys hold every field (if a mod adds one, nothing is shared), so equal keys are equal answers, and a cache is final. On 26.x the six sides of a shape stand in an array that Minecraft itself shares between all empty and
all full blocks. Nobody writes into it, and `BlockCaches.intern` does not either, it makes its own.

Checked by `ShapePoolTest` and `BlockCachesTest` for every state of the game.
