# Why a faster start changes nothing

Everything here either leaves out work whose result is known already, or does it at another time or on another thread. For each part: what is
claimed, why it holds, what checks it.

`tools/duel.sh a damascium -Dduel.reload=3` lists what all 26,000 block states, all items and all letters look like, four times with changing resource
packs. The lists of two launches, one of them with `-Ddamascium.off=start,memory.ModelBakery,memory.SimpleBakedModel`, have to be equal in every byte.

## Theorem 1: the late DataFixer

*`LazyDataFixer` returns what Minecraft's DataFixer returns, for every type, input and pair of versions.*

`DataFixerUpper.update(type, input, version, newVersion)` consists of one `if (version < newVersion)` and returns `input` otherwise. `LazyDataFixer` asks the same
question first. If the answer is yes, it calls the real one, which is built by the same call as in Minecraft, only later. Building reads nothing that changes
after the start: it is made of constants of `DataFixers`. `getSchema` always goes to the real one. Building happens under a lock, so it happens once.

On 26.x the same call also builds the `FileFixerUpper`, which moves the files of older worlds. `LazyFileFixer` hands everything to the real one, except the question whether a world of version `v` needs it. Minecraft
answers `f(v) < latest`, where `f` is `v` or 0 and grows with `v`. For today's version the answer is no (`LazyDataFixerTest`), so it is no for every later one, too, and only older ones need the real one.

`DataFixers.optimize` only fills caches in advance. Whoever has a world of an older version gets that in the background once the title screen is there.

Lost: warnings in the log about entities without a data fixer, which are meant for the developers of Minecraft. The first chunk, player or structure of an older
version waits for the build (0.7 s) if it comes before the background is done.

Checked by `LazyDataFixerTest`.

## Theorem 2: which sides carry something

*`SturdyFaces.of(state)` has the bit of side `s` and type `t` exactly if `t.isSupporting(state, EmptyBlockGetter, 0, s)`.*

The three types ask the state for nothing but `getBlockSupportShape` and are functions of its result `S` and of `s`: the full type looks at the face shape of `S`, the
other two join it with a constant. Shapes do not change. So equal `S` have equal answers, and `ShapePool.intern` replaces a shape only by one with the same cells and
coordinates. A state that is asked for the same shape again gets the bits worked out for the first one.

Checked by `SturdyFacesTest` for every state of the game, all sides and types. Forgotten after `Blocks.rebuildCache`, on 26.x once the game is there, so nothing outlives the caches it was made for.

## Theorem 3: other time, same result

*Strongholds.* `generateRingPositions` draws all random numbers itself and hands over tasks that each have their own random source, made before (`fork`), and read only the biome source
and the tags of biomes. Tags only change with `/reload`, and only if a data pack was changed in the meantime. In the first ten seconds of a world it can then happen that a stronghold is searched for with the new tags already, as it
is with the next start of that world anyway.
So neither order nor thread nor time change a position. The only reader is `getRingPositionsFor`, which waits for the futures. Before it waits, `hurry` gives everything that is
left to Minecraft's own workers. A task is taken from the queue exactly once, by the slow thread or by `hurry`, and none is added to the queue after `isHurried` is set, because both happen under the lock.

*Climate tree.* `RTree.create` is a function of the list, which is immutable. `findValueIndex` is the only reader and waits for it.

*Fonts.* `selectProviders` is a function of the providers and the options, plus the list of equally wide letters it fills. It runs on the thread that has just loaded the providers of
that font, with the same code. The render thread takes the result only if the providers are the same objects and the options are equal, and does it itself otherwise. Only the four
providers of Minecraft that merely look something up take part.

*Classes.* Java loads and checks a class at any time before its first use. Its code first runs when it is used first (JLS 12.4.1), and `Class.forName(name, false, loader)` is not a use.
There are three lists: what the start needs, what a world needs, and what a player only meets later, like the first falling sand, the first bee or the first furnace that is opened. Each of those moments otherwise holds up a frame by up to 30 ms.
A single thread goes through that last list, three seconds after joining and behind everybody else. What follows is about all three.

That loading ahead cannot freeze the start needs an argument of its own. Whoever loads a class holds the lock of its name and may wait for the lock of the mixin transformer. For a circle, somebody has to hold the transformer and
wait for a name a helper holds, which is a class of Minecraft or anything such a class extends or mentions, libraries included. So helpers only start if nobody loads such a class while holding the transformer. Who could:

- Mixin and ASM. The loader gets both from the class loader above, and that is also the one they ask, where nobody ever waits for the transformer.
- MixinExtras. It comes from the same loader as the mods, so that one is asked for everything it needs: Mixin, ASM and `sun.misc.Unsafe`. Fabric's loader only knows by the prefix `java.` that a class is none of its own. For all other names it holds the
  lock and asks the transformer first, even if the class then comes from above. So if the game asks for `Unsafe`, as LWJGL does at the start, or a mod for a class of ASM, while a helper is at the same point in MixinExtras, both wait forever. But a class
  the loader has given before it hands out without the transformer (`findLoadedClass`), and then nobody waits for anything while holding that name. That is why everything of the kind is loaded before the first helper starts: all that the class files of
  MixinExtras mention from elsewhere, the part of it that classes of the game mention, `Operation`, the `Local...Ref`s and the two `...Runtime`s, and what it needed of itself in our launches. `TransformerTest` compares the list with the class files. The list
  is complete for all versions up to 0.5.5, and the game itself looks through a newer one (`Transformer.guest`).
- Plugins of mods. While the transformer changes a class, Mixin calls `preApply` and `postApply` of a plugin and nothing else. All other methods run while the configs are prepared, before `Main.main` and so before any helper. `TransformerGuests` reads
  the bytecode of every plugin: both methods have to be in the class itself and consist of one `return`. Fabric API's only plugin is like that.
- Damascium's own plugin. It hangs `ForeignMixins.Finished` into the transformer, which looks at finished classes with `ForeignMixins`, its record `Change`, Java, ASM and Mixin. `onLoad` has all of them loaded, long before any helper. `ForeignMixinsTest` writes down what is loaded after that.
- Other classes a config can name (`refmapWrapper`, `injectionPoints`, `dynamicSelectors`, the plugin of a `parent`), and extensions somebody has hung into the transformer. `TransformerGuests` and `Transformer` look for them.

If any mod has something else than that, or something that cannot be read, there are no helpers and the game loads its classes for the start and for a world as it does without Damascium. The same goes for NeoForge. Its audit trail for mixins (`FMLAuditTrail`, on 1.21.1 `ModLauncherAuditTrail`) keeps the class that is being changed and the list for it in two fields without a lock, so two threads can write into the same list. It does so rarely enough for a game that mostly loads classes on one thread, but helpers would load thousands at the same time.
What a player meets later is then loaded by the game's own thread, one class every 20 ms between two frames (`ClassList.loadRemaining(Executor)`). That is where the game loads classes anyway. It holds no lock there, loads the class as its first use would, only earlier, and so waits for nobody it would not have waited for then. With less than four cores it is done like that as well.

1.21 and 1.21.1 share their lists, 1.21.11 has its own, and the versions from 26.1.2 on share one set again, from which the build of each version leaves out what that version does not have.
Not looked for, because it would mean reading every mixin of every mod: an `@At` that names a class of its own instead of one of Mixin's kinds.

*Names.* The loader sets its table of names up when somebody asks for it first. After `Leftovers.forgetNames` (Fabric only, NeoForge has no such table) it is in the state it was in before that.

Checked by `BackgroundWorkTest`, `ClassListTest`, `TransformerGuestsTest`.

## Theorem 4: packed letters

*`CompactGlyphs.get(c)` has the same borders, width and 16 lines as the letter Minecraft has read, and exists for the same `c`.*

A line of width 8, 16, 24 or 32 comes from Minecraft left aligned in 32 bits. For 8 and 16 bits, `CompactGlyphs.of` checks that the rest is zero, so shifting it to the right and back loses nothing. For 24 and 32
bits it is kept whole. Borders are checked to fit into a byte. If anything does not fit, everything stays as Minecraft made it.

Checked by `CompactGlyphsTest` on random letters of all widths.

## Theorem 5: shared faces

*Every list of faces of every model has the same number of faces in the same order, and each has the same corners, tint, side, sprite, shade and, on NeoForge, smooth or flat light.*

A face is replaced only by one that is equal in all of these, compared in full and not by hash. Faces of other classes stay. Lists are replaced by ones with the same elements. Nobody writes to
`BakedQuad.vertices` after baking: `FaceBakery` fills the array before the face exists, and the readers (`VertexConsumer.putBulkData`, `ModelBlockRenderer`, Damascium's own `PackedQuad` and `MeshSink`) only read. The pool lives as long as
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

## Theorem 10: models on all cores

*`ModelOven` bakes the same models as `ModelBakery.bakeModels`, and states that shared one still do.*

What comes out of a model is a function of the model, of those it is made of, of the rotation and of the textures. Nothing of that is written to while baking: all models and their parents were loaded and joined before, `ItemModelGenerator` has no memory, and each task
builds its lists itself. So it makes no difference which thread bakes what, and when.

`FaceBakery` is the exception. `bakeQuad` shrinks the texture coordinates of the face it was given, uses them, and puts them back. Two models with the same parent have the same face, so a second thread could see the shrunk ones, or put back what it had read of them, and from then on the face would be wrong.
`FaceBakeryMixin` gives each call a copy. The numbers in it are the same, `bakeQuad` calculates with the copy only, and nobody writes to the face itself any more. Putting the coordinates back is then without effect, since the copy is forgotten.

Three things do have a memory. The cache of parts is a concurrent map now, and if two threads bake the same part, both go on with the one that was put in first, so there still is only one of each. `QuadPool` does the same for faces. The list of missing textures is only written
to by one thread at a time, and every texture that is missing passes through it, because only the others are remembered.

Minecraft bakes a model once for each state that has it, `ModelOven` once for all of them, and hands the same one to each. A baked model never changes.

*Everybody else stays in charge.* If a mod has a mixin in one of the classes that take part, or takes part through the Fabric API, there is no `ModelOven`. Models of other classes, those with a geometry of a mod (NeoForge), those that need a model nobody has loaded and those that fail are left out,
and Minecraft bakes them afterwards as always and says what is wrong with them.

Checked by `ModelOvenTest`: all 28,000 models, face by face.

## Theorem 11: states on all cores

*`StateModels` finds the same model and the same group for each state as `BlockStateModelLoader.loadAllBlockStates`.*

What `loadBlockStateDefinitions` finds out about a block depends on its file, its states and the colors, none of which anybody changes meanwhile. It keeps three things: the definition it is working on, the groups, and the number of the next one. Each part of the blocks has a loader of its own,
so these are not shared. The models are handed on in the order of the blocks, as before. Groups never go across blocks, so only their numbers have to be moved: a part that starts with 1 behind `n` groups gets `n` more, and that is the number the only loader would have been at. The group 0 of everything that cannot be
seen stays 0. ∎

## Theorem 12: letters that are there already

*`GlyphTables` hands out the table that reading the file again would make.*

A table is a function of the bytes of the file and of the list of widths, and both are the key, the bytes as their SHA-256. Nothing changes a table once it is read: its letters are only looked up, and closing it does nothing (`GlyphProvider.close`, which `UnihexProvider` leaves as it is). ∎

*Asking a table for its letters in advance does nothing.* `FontManager.finalizeProviderLoading` asks for each letter until one provider has it, and forgets the answer. That is there for providers that only begin to work when they are asked. Those in `FontSelection.TABLE_TYPES` only look something up,
so without the questions they are as before. If a font has any other provider, all questions are asked. ∎

## Theorem 13: a new chunk

*After `enableChunkLight` the same sections are marked as before.*

For each of the `n` sections of a new chunk, from bottom to top, Minecraft marks the section and all 26 around it. In the nine columns this reaches the heights `-1 ... n`, and in each of them section `i` marks the heights `i - 1`, `i` and `i + 1`.

- `ChunkArrival` lets only every third section do it, beginning with the first, and the last one. Sections `0, 3, 6, ...` mark `-1 ... 1`, `2 ... 4`, `5 ... 7` and so on without a gap, up to at least `n - 2`. The last one marks `n - 2 ... n`. Together that is `-1 ... n`, and none of them marks anything else.
- Marking a section twice is the same as marking it once, in Minecraft's own renderer as in ours: a mark is set, and nothing takes it away before the loop is over, as it runs on the one thread that reads marks.
- What else the loop does, telling the light engine which sections are empty, happens for every section as before, and does not look at marks. ∎

With 24 sections, 243 marks are left of 648. `ChunkArrivalTest` compares both sets for every height of a world.

## Theorem 14: programs ahead of time

*The first world is drawn by the same programs as before, and waits for none of them.*

`Program` keeps every program under its name and defines, and compiles it when somebody asks for the first time. `ProgramPreparation` asks earlier, once per picture of a menu or of a world that still loads. The second one matters if a launcher starts right into a world.

- What comes out depends on the text of the shader, the defines and the driver. None of them changes while the game runs, so it does not matter who asks first.
- `ProgramPreparation` calls the same methods as the constructors of the renderers. If the player chooses another shader pack or view distance, it begins again with what these need. A program that it does not know, or did not get to yet, is compiled when the world needs it, as before.
- Compiling and linking changes neither the program in use nor any other state that a draw depends on. ∎

A world with a shader pack is opened before the pack is on the screen, because the pack looks at the dimension first. An engine without the pack would compile 22 programs and be thrown away before the first picture, so there is none until then (`Engine.isTooEarly`). Nobody draws the world meanwhile, and whatever changes in it is read when the engine begins. Until then Minecraft's own search is told about the chunks that arrive and has a single column to look through.

The startup test fails if the game compiles a program too late (`LatePrograms`): after the world was opened from the menu, or, right from the launcher, after the player was in it.

*From 1.21.11 on* Minecraft compiles all pipelines for drawing when it loads its shaders, ours among them. Only the six kernels that find out what is hidden are unknown to it, and `Engine.prepare` compiles one of them before each picture of a menu. Their texts depend on nothing but the
version, so nothing has to begin again. If one does not compile, the world tries once more and says so, as before.
