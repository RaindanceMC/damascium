# Ground: why every block of a new chunk is the one that Minecraft puts there

Code in `ground/`, mixins in `mixin/ground/`. New chunks are what a server works on most as soon as somebody walks into land that nobody has seen, and Distant Horizons lets the same generator make its far away land.

**What Minecraft does.** A chunk of the overworld has 98,304 blocks. A *density* decides for each of them: above 0 there is stone, else air or water. It is calculated from many noises at the corners of *cells*, 4 × 8 × 4 blocks
large, and interpolated in between. Then Minecraft visits every block of every cell, from the sky down to the bedrock: it moves up to eight interpolations by one step, and asks the *aquifer* what is in a hole, which looks for the
closest three of twelve places around it. For most blocks all of that is only done to find out that air is air and stone is stone.

**Rounding.** All numbers are `double`, and "the same" means every bit. *fl(x)* is *x* rounded to the closest `double`, *u* = 2⁻⁵³. Rounding keeps order: if *x* ≤ *y*, then *fl(x)* ≤ *fl(y)*.

**Lemma 1 (one interpolation).** *Let r̂ be what `Mth.lerp(t, a, b)`, that is fl(a + fl(t · fl(b − a))), gives for 0 ≤ t < 1, and K ≥ |a|, |b|. Then min(a, b) − 6Ku − 2⁻¹⁰⁷³ ≤ r̂ ≤ max(a, b) + 6Ku + 2⁻¹⁰⁷³.*
The exact value *a + t(b − a)* lies between *a* and *b*. The difference has a relative error of at most *u*, the product another one (or, if it is tiny, an error of at most 2⁻¹⁰⁷⁵), both together at most
|*b − a*|(2*u* + *u²*) ≤ 2*K*(2*u* + *u²*). The sum adds a relative error of at most *u* on something that is not larger than *K*(1 + 5*u*). ∎

**Lemma 2 (one cell).** *Whatever order the three interpolations between eight corners have, the result lies between the smallest corner minus w and the largest plus w, where w = K · 2⁻⁴⁸ + 2⁻¹⁰²² and K is the largest |corner|.*
Three times Lemma 1, with a *K* that grows by less than the factor 1 + 7*u* each time, gives less than 19*Ku* + 2⁻¹⁰⁷¹. *w* is 32*Ku* + 2⁻¹⁰²², and adding it to the corner costs at most another 2*Ku* + 2⁻¹⁰⁷⁵. ∎

**Theorem 1 (`DensityBounds`).** *For each cell, `low` ≤ value ≤ `high` holds for whatever the density function gives anywhere in the cell, in Minecraft's own arithmetic.* By induction over how the function is built:

1. An interpolated function: Lemma 2. A constant: itself. What a cache holds (`CacheAllInCell`, `CacheOnce`, `Cache2D`) is what the function in it gives.
2. *a + b*, *a · b*, *a + c*, *a · c*: each is one operation on `double`, and since rounding keeps order it takes its smallest and largest values at the ends of the two ranges. For the product those are the four products of ends. Minecraft's product is 0 without
   looking at *b* if *a* = 0. Then 0 lies in the range of *a*, so 0 lies between the four products.
3. min(*a*, *b*): Minecraft gives *a* without looking at *b* if *a* is below the lowest value *m* that *b* claims to have. Nobody has to believe that claim: in that case the result is *a*, at most min(`high`(*a*), *m*); else it is at most
   min(`high`(*a*), `high`(*b*)). `high` is the larger of the two. `low` is min(`low`(*a*), `low`(*b*)) in both cases. max(*a*, *b*) is the mirror image.
4. |*a*|, *a²*, *a³*, half or a quarter of the negative: they rise with |*a*| or with *a*, also when rounded. `clamp` does as well.
5. `squeeze` is *c*/2 − *c³*/24 with *c* = *a* limited to [−1, 1]. The exact function rises, its values stay below 0.46, and four operations each err by at most 2⁻⁵⁴, so the ends are widened by 2⁻⁵⁰.
6. A choice by range: if the range of the input lies entirely inside or entirely outside, it is the range of that branch, else both together.
7. The ground that structures ask for (`Beardifier`) is exactly 0 in cells that none of them reaches (theorem 14). Everything else may be anything from −∞ to ∞. If something is not a number, it compares as false below, and nothing is skipped. ∎

**Theorem 2 (air).** *Let y be a height in a chunk. If the density of a block there is not above 0, there is air, provided that*

- *the fluid that belongs to height y everywhere (`FluidPicker`) is not lava at y, and*
- *of all places the aquifer could look at from height y anywhere in the chunk, the highest water level M is ≤ y, and either M ≤ y − 5 or all levels are equal.*

The aquifer (`NoiseBasedAquifer.computeSubstance`) looks at three of these places, the closest first, with levels *A*, *B*, *C* ≤ *y*. A place whose level is not above *y* has air at *y*. So the first one says "air", and that is the answer unless a
*pressure* between two of the places, times a factor above 0, lifts the density above 0.

1. The pressure between places with levels *A* and *B* is 0 if they are equal.
2. Else it is 2 · (*n* + *p*) with *p* = (|*A* − *B*|/2 − |*y* + ½ − (*A* + *B*)/2|) / 2.5, as neither of them has lava or water at *y*. The bracket is max(*A*, *B*) − *y* − ½, exactly, since those are halves of small integers. With max(*A*, *B*) ≤ *y* − 5 it is
   ≤ −5.5, so *p* ≤ −2.2, and below −2 Minecraft takes *n* = 0. The pressure is negative.
3. A density ≤ 0 plus something ≤ 0 is not above 0. All ways through the rest of the method give the answer of the first place. ∎

For dimensions without aquifers, air is where the fluid of the height is air. That is their whole rule.

*Which places.* From a block at (*x*, *y*, *z*) Minecraft looks at the grid columns ⌊(*x* − 5)/16⌋ and the next one, the same for *z*, and the layers ⌊(*y* + 1)/12⌋ − 1 to + 1. For *x* in a chunk those are its own column and the two next to it. So nine places in
each of three layers are all there are. Where a place is and which level it has is a function of the seed and the place alone, so it does not matter that somebody asks for it earlier than Minecraft would.

**Theorem 3 (cells).** *Leaving out these cells changes nothing:*

- *`high` ≤ 0, and theorem 2 holds for every height of the cell. All its blocks are air, and Minecraft does not write air.*
- *`low` > 0, and there cannot be an ore vein. All its blocks are the stone of the dimension.* A block with density above 0 is left to the veins, and those leave it alone if its height is outside of −60 to 50, or if |toggle| < 0.4: they compare |toggle| plus
  something ≤ 0 with 0.4. Theorem 1 gives the range of the toggle.

What the interpolations hold afterwards is set anew by the next cell that is not left out, from the corners alone. The aquifer remembers if the last block it was asked about has to flow, and caves read that before they ask about a block of their own. So the last block
of the chunk is always asked about, or any other with a density above 0 if it has one: the answer is no for all of them. ∎

**Theorem 4 (heights).** *For 128 stones that are written from top to bottom it is enough to tell the height maps about the 16 highest.* `Heightmap.update` with a block that counts at height *y* leaves the entry of the column at *y* + 1 or higher. Each lower
stone of the same column is at least two below that, and `update` returns at once. ∎

**Theorem 5 (biomes, `BiomeLayers` and `BiomeColumns`).** Minecraft asks for a biome in 1,536 places of a chunk. Each time it calculates six *climate* values, among them the depth, and looks for the entry in a list of 7,593 whose ranges they are closest to. The
distance is a sum of seven squares of whole numbers, one for each value and one that belongs to the entry. *All these answers follow from one search per column and per range of depths that occurs in the list.*

1. *Five values are the same in the whole column.* `BiomeColumns` only takes them if they are built from constants, from noises that multiply the height by 0, and from what the chunk has stored per column (`FlatCache`, which holds every column of the chunk). None of those
   depends on the height. ±0 times something plus a constant that is not −0 is the constant.
2. *What Minecraft's search finds.* It goes through a tree in a fixed order and starts with the entry that it found the last time in the same thread. It enters a branch if the distance to the box around the branch is smaller than the best so far, and takes an entry if
   it is strictly closer. No box is further away than what is in it. So the result is the last entry if nothing is closer, and else the first one in the order of the tree among the closest.
3. *One layer.* Entries with the same range of depths form a *layer*. In a column the distance of an entry is *r* + *d*², where *d* only depends on the layer and the height, and *r* only on the entry and the column. So the closest of a layer are those with the smallest *r*
   at every height, and the first among them is always the same. `BiomeLayers` finds it with Minecraft's search in a tree from which the other layers are left out, which keeps the order.
4. *All of them.* The smallest distance is the smallest *r* + *d*² of all layers, and the first entry with it is the first of those that the layers with this sum have. Then the last entry is compared, as in 2.
5. *Numbers.* The ranges fit into 16 bits and climate values up to 2²⁸ are allowed, so no sum gets above 2⁶³. For anything larger, which only a broken data pack makes, `BiomeColumns` lets Minecraft search.

The places are asked for by Minecraft's own code in its own order, and it finds the same last entry afterwards. ∎

**Theorem 6 (surface and caves side by side, `ParallelSurface`).** Minecraft calculates biomes and stone on all processor cores, but puts grass, sand and caves on in a single queue, together with trees, structures and light. *Surface and caves of different chunks can be made
at the same time and in any order, and every chunk still gets what Minecraft puts there.*

1. *What they write.* Both steps are declared to change blocks in no chunk but their own. They write its blocks, heights, places where water has to flow, the mask of its caves and what its `NoiseChunk` remembers. The next step of a chunk only starts when the one before is
   finished, and a chunk is only saved when nobody works with it, so there is one thread at a time for all of these. The futures in between make what one thread wrote visible to the next.
2. *What they read of others.* The surface reads biomes up to one chunk away. All chunks there have theirs by then, and no later step changes them. Caves ask every chunk up to 8 away for its position and for the carvers of its biome. The first one to ask stores the answer
   there. It only depends on the position and the seed, and it is an object that exists since the start, so it makes no difference who stores it, or if two do.
3. *What belongs to all.* The generator, the noises, the rules for the surface and the settings of the carvers never change after the start. Noises that are made on demand are in maps for several threads. What a search for a biome or a temperature remembers belongs to a
   thread, and which thread that is has always been open: the queue runs on the same ones. The random numbers of both steps start anew for every chunk or column from its position and the seed.
4. *What is left out.* Next to chunks from before 1.18 both steps update the heights that are stored for the transition between old and new land, which is shared. They stay in the queue if there is one within the range that Minecraft looks at, and so do chunks that are
   upgraded, and those that were loaded half finished, because they have to look at structures again. If another mod changed one of the classes, or brought rules or carvers of its own, everything stays in the queue.
5. *Errors.* If a step fails, the future passes it on to where failures of the stone go, and the server stops with a report as before. ∎

**Theorem 7 (below the surface, `SurfaceCover` and `BelowSurface`).** Minecraft goes through every column from the top to the bedrock and asks a tree of rules about each stone: which biome is here, how deep is it, is there water above? Far down the answer is always one of
three: it stays stone, it becomes deepslate, or a random number that belongs to the place decides. *`BelowSurface` finds out at which heights this is so, and there all stones of a layer can be answered at once.*

1. *What a rule says without knowing the block.* For a fixed height *y* below the *surface level* of the column, a condition is true, false, *varies* or *depends*. "Above the surface level" is false. A vertical gradient is true at and below its lower end, false at and above
   its upper one, and varies in between, where Minecraft compares it with a random number made from the place alone. A height is above another one or not, if neither the depth of the stone nor that of the surface is added. Everything else depends, and so does whatever is unknown.
2. *Rules.* A block is what it is. The bands of the badlands vary: they are calculated from the place. A rule behind a condition says nothing if the condition is false or the rule itself says nothing, the same as the rule if the condition is true, and else it varies or depends,
   whichever of both is worse. In a sequence the first rule that says something wins. So if all rules before it say nothing, a block is certain; if one of them varies, the sequence varies; if one depends, it depends. By induction over the tree, whatever is certain is what
   Minecraft gets at this height for every stone, and what varies is the same for any depth, water and biome.
3. *Where.* Let *D* be the lowest height where the tree depends. In a column with surface level *S*, everything below min(*S*, *D*) is answered this way, or below *D* if no rule asked for *S*. Above, `SurfaceCover` does what Minecraft does: the depth of the stone, the
   water above it and the cave below it are counted from the top, and nothing further down is ever counted, because the rest does not ask for it.
4. *The order.* A column only reads itself, and the heights of its neighbors. Whether something is stone, in the sense of not air and not fluid, does not change, because only blocks with this property are put in place of others with it. So the heights stay as well, and it does
   not matter that the deep layers are written after all columns are done. Icebergs only change air and water above *S*, and the pillars of the badlands only look for the first stone from above, before their own column is touched.
5. *Whole layers.* In a section 256 blocks at the same height are neighbors in memory. `BlockRows.replace` exchanges one number for another in all places of a `long` at once: for a place *v* with *b* bits, ((*v* mod 2ᵇ⁻¹) + 2ᵇ⁻¹ − 1) or *v* has its highest bit unset exactly if *v* = 0,
   and no sum reaches the next place. How many blocks tick or are not air stays the same, as both kinds do neither.
6. *Biomes.* The biome of a block is one of those that are stored 2 blocks before to 5 blocks behind it, so in the chunk itself or one next to it. `SurfaceCover` gets these nine once instead of for every block. The step cannot start before they have their biomes, and those stay. ∎

**Theorem 8 (noise in columns, `ColumnOctave`, `ColumnNoise` and `ColumnCache`).** The density at the corners is made of noises, each of them the sum of up to 40 *octaves*. For one value an octave takes the eight corners of a cube of its own around the place, looks up 14 numbers in
a shuffled table to give each corner a direction, multiplies it with the way from there, and interpolates. Minecraft asks for the corners of the chunk in columns, 49 of them one above the other. *`ColumnOctave` keeps what does not depend on the height, and every value has
the same bits as Minecraft's.*

1. *What stays.* The way along x and z, both of their weights in the interpolation and the first two numbers from the table only depend on x and z. The other twelve also depend on the whole part of the height, which often stays the same for many corners, because most octaves
   are far larger than 8 blocks. They are looked up again if one of the three whole parts changes.
2. *Same bits.* Minecraft calculates *fl(fl(fl(g₀x) + fl(g₁y)) + fl(g₂z))* for a corner with the direction *g* and the way (*x*, *y*, *z*). `ColumnOctave` stores *fl(g₀x)*, *g₁* and *fl(g₂z)* and does the rest in the same order. Java rounds every step the same way each time, so the
   result is the same, and what follows is Minecraft's own interpolation with the same numbers. The sums of the octaves are formed in the same order as well.
3. *Which column.* Places are compared by their bits, so −0 and 0 are different ones. The first question in a column goes to Minecraft's own noise. Only the second one shows that there is a column at all, and the noises of the aquifer, which jump around, lose nothing.
4. *Who has it.* `ColumnCache` takes the place of a noise in one `NoiseChunk` only, and one thread at a time works with that. Interpolations and caches ask it the same questions as before. ∎

**Theorem 9 (water of the caves, `AquiferLevels`).** Below the ground Minecraft divides the world into cells of 16 × 12 × 16 blocks, puts one *spring* somewhere in each of them, and works out how high its water stands. For that it searches the surface in 13 columns up to 48 blocks
away. A chunk needs the cells around it as well, so up to nine chunks work out the same spring. *What comes out only depends on the world, the place of the spring and whether the chunk has stored that place per column. So it is worked out once and kept.*

1. *Levels.* Call a function *level* if it has the same value at every height, and *known* if its value only depends on the place. Constants, the noises that shift others, islands of the End, and shifted noises that multiply the height by 0 and add a level function are level.
   Other noises and gradients are known. What Minecraft builds from functions (sums, limits, ranges, splines, and so on) is level if all parts are, and known if all parts are known. All of this is one value from other values without a memory.
2. *What a chunk stores.* `FlatCache` answers for the columns of its chunk with the value at height 0 in the corner of their 4 × 4 blocks, and asks the function for all others. `Cache2D` answers with the last value as long as the column is the same. If their function is level, the second is
   the same as the function, and the first one depends on the place and on whether the chunk has the column. For a corner of 4 × 4 blocks it does not even depend on that. `AquiferLevels` refuses worlds where one of the two has a function that is not level. The other caches only answer the chunk itself, and pass on
   questions about single places. Next to old chunks functions are blended with the old land, and nothing is shared there.
3. *The surface.* `preliminarySurfaceLevel` rounds x and z down to such a corner and asks from the top to the bottom of the world. So by 1 and 2 it is the same for every chunk.
4. *The spring.* Everything else that `computeFluid` asks for are noises, *erosion* and *depth* at the place of the spring, all of them known, and the fluid that belongs to a height, which the generator answers from the height of the sea. So the result depends on the place, and through 2 on
   whether the chunk has stored the column. Both are part of the key.
5. *Many threads.* The table belongs to the noises of one world and is only used for the settings that it was made with. An entry never changes and holds its own key. Java shows other threads such an object whole or not at all. Two entries that need the same place in the table replace each other, and whoever
   does not find his works it out again. ∎

**Theorem 10 (building only once, `Blueprint` and `SharedSpline`).** What a chunk calculates with is a graph of functions: noises, sums, splines, and caches that belong to this chunk alone. Minecraft builds it anew for every chunk. It goes through some thousand functions of the
world and compares each one, with everything in it, to those that it already has. That took more time than the stone itself. *`Blueprint` writes down the graph that Minecraft has built for the first chunk, and builds the same one for all others.*

1. *The graph does not depend on the chunk.* `mapAll` goes through the functions of the world in a fixed order and calls `wrap` for each of them with its parts already replaced. What `wrap` does depends on the kind of the function, on whether it has seen an equal one, and on whether the
   chunk is next to old land. Nothing is built from a blueprint next to old land. For the rest, by induction over the order: two functions of one chunk are equal exactly if those in the same places are in the other one. Caches and noises are only equal to themselves, constants are the same for both, and
   everything else compares its parts. So the same places end up with the same kind of function, and parts that are shared in one chunk are shared in the other.
2. *Limits.* A few functions also store the smallest and largest value they can have. Those follow from the parts, and the only part that chunks bring along is the ground for structures. A blueprint is only used if that one names the same two limits.
3. *What is new and what is shared.* Caches are built with Minecraft's own constructors, in the order in which Minecraft built them, so they fill themselves with the same values and are in the same lists. `Blueprint` checks these lists. A function without a cache in it has no memory, and
   Minecraft itself shares noises and constants between all chunks. Whatever is above a cache is built again with the new one. For a kind of function that it does not know there is no blueprint, and Minecraft goes on building every chunk of this world.
4. *Splines.* A spline asks for a *coordinate*, looks for the two points next to it, and asks the splines there. Their coordinates are the same three or four functions over and over again, so every chunk had a copy of the whole tree only to have its own caches in there. `SharedSpline` keeps the tree once
   and gives it the coordinates by number. It does the same operations in the same order, with one difference: each coordinate is asked for once per place. Asking twice gives the same answer. A function without a memory has no choice, and a cache that has just been asked about a place knows it.
5. *Biomes.* Minecraft goes through the six functions for the climate a second time and finds, for each of them, what it has built before, since it is in the list of what it has seen. `Blueprint` returns that at once. ∎

**Theorem 11 (one biome all around, `ChunkBiomes`).** The biome of a block is that of one of the eight corners of a cell of 4 × 4 × 4 blocks, shifted by two, in which it lies: the one that is nearest after each of them has been moved a little by a random number that
belongs to it. Finding it takes eight times nine random numbers, for every block that a rule asks about. *If all eight have the same biome, that is the answer, whichever is the nearest.* `ChunkBiomes` notes for every cell of a chunk whether this is so, when somebody asks for
the first time, and what biome each corner has. The biomes stay the same while a chunk gets its surface (theorem 7.6). In all other cells, and outside of the chunk, Minecraft's own code decides. If another mod changes that code, `ChunkBiomes` is not used. ∎

**Theorem 12 (letting go of the noise).** Minecraft keeps the `NoiseChunk` of a chunk, with all of its functions, caches and the water of its caves, until the chunk is finished. Around the land that is loaded, there is always a ring of chunks that wait half
finished for as long as the player stays there. *Nobody misses it after the caves.* Four steps ask a chunk for it: biomes, stone, surface and caves, in this order, and each runs once. It is only ever asked for with `getOrCreateNoiseChunk`, which builds another one if
there is none, as it does for every chunk that was saved half finished. What it is built from, the seed, the settings, the place, the structures around and the old land around, is the same all the time after the structures are known, and everything it remembers
follows from that. So whoever still asks, a mod for example, gets the same answers. ∎

**Theorem 13 (trees, ores and structures side by side, `ParallelFeatures` and `Neighborhoods`).** What theorem 6 leaves in the queue is what takes longest there: Minecraft *decorates* one chunk after the other in the whole world. In which order it does so has always been open, because it depends on
who asks for which chunk first. *With `ParallelFeatures`, many chunks are decorated at the same time, and there is an order of Minecraft's in which every block would be the same.*

1. *Who meets whom.* Decorating is declared to change blocks up to 1 chunk away, and `WorldGenRegion` ignores and reports whatever goes further. Minecraft only promises that chunks up to 1 away have their stone by then. What is further away may still be empty or at work, in Minecraft as well, so nobody can rely on a look at it, and one more
   chunk is only added to be on the safe side. So two chunks do not notice each other if neither changes what the other one looks at, which is certain from a distance of
   1 + 2 + 1 = 4 chunks on. `Neighborhoods` only begins with a chunk if none closer than that is at work, and both looking for that and writing it down happen under one lock.
2. *The order.* Take the chunks in the order in which they began. If two of them were at work at the same time, they do not notice each other, so it makes no difference that the first one had not finished. Of all others, the earlier one had finished before the later one began, and the lock makes what it
   wrote visible. So every chunk found what it would have found if they had come one after the other in just this order.
3. *Light.* It begins with finding the highest blocks of a chunk, and from then on whoever changes a block there tells it. But that only holds once the step has been written down, which happens on another thread. In between Minecraft may put leaves into the chunk that nobody tells the light about. So this step
   counts as work as well, from its beginning until it is written down, and nobody next to it decorates meanwhile. It changes nothing that decorating looks at, so it can go on in many chunks at once, and next to those that are 2 or more away.
4. *What belongs to all.* Features are made of settings that never change. The one exception is a property that `RandomizedIntStateProvider` looks up once, and everybody finds the same. Random numbers begin anew for every chunk. What features ask outside of their chunks, such as shapes of blocks, the server
   asks at the same time as ever, and it grows trees with the same features while the queue is at work.
5. *What remembers.* Pieces of a structure know whether they already have their chest, their spawner or their height, and a structure is far larger than 4 chunks. Those of strongholds and jungle temples even share the selector for their stones. So all parts of structures are built one after the other, by whoever holds
   the one lock for that. Where the blocks of one kind are in a template is remembered with it, and is also asked for while a structure is planned, in the queue, so that has a lock of its own. Whoever holds this small one asks for no other, so nobody waits in a circle.
6. *Other mods.* What their features remember is unknown, and so is what they have built into Minecraft's. All of these share the lock of the structures, and among each other they come one after the other as before. If another mod changes the steps, the generator or the region, or has a generator of its own, the queue stays.
7. *It goes on.* Whoever finishes looks for those that wait for this place, and begins with the most urgent of those that are free now, which are the ones near a player. There are finitely many chunks around each other, each is decorated once, and none of them waits for another while it is at work. A failure also makes room, and goes where
   it has always gone. ∎

**Theorem 14 (ground around structures, `StructureReach`).** Villages stand on a little hill of their own, and trial chambers and ancient cities have walls of stone around them. For that, Minecraft adds something to the density of every block: it goes through all pieces of structures near the chunk, and
through the *junctions* where they were put together. *In a block that is 12 or more away from every box, along any axis, all of it is exactly 0*, where the box of a piece also contains the height of its ground, and that of a junction is a single block.

1. *Buried* and *encapsulated* pieces add 1 − *d*/6, cut off at 0, where *d* is a length with three parts. For encapsulated ones each part is half of the distance to the box along one axis, for buried ones only the vertical part is halved, and counts from the ground. If one of the distances is at least 12, then *d* ≥ 6, also
   when rounded, because rounding keeps order and 36 and 6 are numbers of their own. `clampedMap` then gives its end, 0, and for exactly 6 it
   calculates 1 + 1 · (0 − 1), which is 0 as well.
2. Pieces with a *beard* and junctions look up a table that has entries for distances from −12 to 11, and add 0 for all others.
3. The sum begins with 0, and whatever is added to it later is 0 as well. Adding 0 to a number does not change any bit of it, and the sum cannot be −0, since 0 + (−0) = 0.

So for a cell that no box widened by 12 touches, the function is 0 everywhere, theorem 1 gets its range, and `compute` has its answer without looking at a single piece. In all other cells Minecraft's own code runs. If another mod changes that code, every cell counts as touched. ∎

**Theorem 15 (one noise, many questions, `SharedNoises`).** For the biome of a single place, Minecraft works out six climate values, each from the beginning. Five of them are noises that are moved by the same two others, and the depth asks for three of these once more, some of them several times. A stronghold looks at 3249
places for one with a biome it likes, and there are 128 of them. *`SharedNoises.in(climate)` gives the same values, bit for bit.*

1. The density functions of the climate are records, so two are equal only if they are of the same kind and have equal parts, or they are equal to nothing but themselves. A table of noise only knows itself, so an equal one is the same object. Minecraft's noises keep nothing in between and use no random numbers after they were made: their value is a function of the record and the place.
   So equal functions have equal values at equal places, and one of them can stand for all.
2. `mapAll` builds the same function from replaced parts. Only the noises are replaced, by one that hands the place on and returns what comes back, or what came back for the same x, y and z the last time. By 1, both are the same number.
3. Everything else computes with its parts as before, in the same order. By induction from the noises up, every value is the same.

Which biomes are found, and how many random numbers are drawn for choosing among them, only depends on these values. The remembering functions belong to one search and so to one thread. ∎

**Newer versions of Minecraft.** The proofs above are about 1.21.1. 1.21.11, 26.1.2 and 26.2 have the same generator with a few changes, and `ground/` runs there as well:

1. *Theorem 2.* The aquifer looks for no water at all above a height that it works out from the surface around the chunk. There a hole gets the fluid that belongs to its height, which is air by the first condition of the theorem. `AirHeights` knows this height and does not
   look for water either.
2. *Theorem 9.* The surface is a function of its own, `FindTopSurface`: it asks one function where to begin, goes down in steps and stops where another one is above 0. It is level if the first one is level and the other one known, else known if both are.
3. *Theorem 10.* `FindTopSurface` has no memory, so it is shared or built again like a sum. The same is true for `IntervalSelect`, which has taken the place of `WeirdScaledSampler` in 26.2: it chooses one of several functions by the value of another one, and those are
   ordinary noises, each with its own `ColumnCache`.
4. *Theorem 14.* Minecraft itself answers 0 outside of a box around all pieces that reaches 24 blocks further. That is more than 12, so it never contradicts `StructureReach`.
5. *Theorem 7.* 26.2 collects the biomes of the nine chunks and tells the rules, which do not ask for one that is not there. `SurfaceCover` passes that on. `BelowSurface` takes a condition for false if all the biomes it wants are missing (`AbsentBiomes`), as Minecraft does. Otherwise the sulfur caves, which are asked for at every height, would leave nothing to answer at once.

From 26.3 on the generator is another one, and nothing of `ground/` is used there but `GuessedLand` and its helpers.

NeoForge makes a slightly different world than Minecraft: of the 837 chunks that `PlanetTest` compares, 139 are not the same on 26.2, with none of our mixins. So it has lists of its own there, made by itself.

**What checks this.** `StructureReachTest` adds up random pieces and junctions of all kinds for random blocks with Minecraft's formulas, leaves out nothing, and compares every bit. `DensityBoundsTest` builds random functions with random corners, among them zeros, numbers of all sizes and signs, and compares every block of the cell with its range. `AirHeightsTest` goes through random water levels, distances and densities around the
edges of theorem 2 with Minecraft's own aquifer. `BelowSurfaceTest` asks thousands of random trees of rules about every height with random depths, water and biomes, and compares with what `BelowSurface` says. `BlockRowsTest` exchanges numbers of every width one by one as well. `ColumnCacheTest` goes through columns, jumps and single places in many random noises, and compares every bit with Minecraft. `AquiferLevelsTest` compares every spring of neighboring chunks with what Minecraft works out without the table. `ChunkBiomesTest` asks for every block of chunks with biomes of all sizes. `SharedNoisesTest` compares the climate of thousands of places in three dimensions, and what a search finds, with its random numbers. `SharedSplineTest` asks thousands of random splines, some of them out of order or with numbers that are none, and compares every bit. `PlanetTest` also forgets the noise between any two steps, and gets the same chunks. `BlueprintTest` goes through the graphs of chunks in eight kinds of worlds, one built by Minecraft and one from a blueprint, and compares every function, what they share, and the order of the caches. `BiomeLayersTest` searches in random lists, small ones full of ties and the real one of the overworld, side by side with Minecraft. `PlanetTest` compares every block, height, biome, cave and place where water has to flow in 836 chunks with a list that Minecraft wrote without this mod: overworld, Nether, End, amplified, caves, floating islands, and
with structures standing around. It works on many of them at once, 196 of them side by side with the same neighbors. `NeighborhoodsTest`
lets 3000 chunks close to each other go through eight threads and counts in every chunk around them who changes it and who looks at it. The game itself does not make the same world twice, so there is nothing to compare block by block: of 859 chunks with
the same seed, 508 were different after two runs without `ParallelFeatures`, and 707 with and without it, since more chunks change places in the order. How often each ore is there stayed the same within 0.2 % either way.
