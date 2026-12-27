# World: why these shortcuts change nothing

Code in `world/`, mixins in `mixin/world/`. The tests in `src/test/.../world` compare each part with Minecraft's own code on random inputs.

**Kinds.** Bits per block state, taken from Minecraft's own cache of that state and made anew whenever Minecraft makes that cache anew. A bit about shapes is
only set if no class between the block and `Block` changes them (found by signature). Fences, fence gates and walls do, but only look at their state. States whose shape depends on
the place carry `DEPENDS_ON_PLACE`, and then Minecraft's own functions are asked. If a mixin of another mod has a say in the shapes of `BlockBehaviour` or its states, as
mods do that let players walk through walls, every block counts as one that may collide, even air.

**Lemma (sections).** A section only contains states of its palette. So the union of the bits of the palette has every bit that any block in there has. Palettes
only grow, except when a section is read from a packet, which forgets the union. Palettes of the whole game (over 256 states) count as "everything".

**Theorem 1 (sky light sources, `SkyDepth`).** `ChunkSkyLightSources.fillFrom` finds for each column the highest edge between two blocks that stops sky light:
either the lower block takes light, or the bottom of the upper one and the top of the lower one together cover the whole face. If both faces are empty shapes, the
second never holds. So two bits per state decide nearly all edges, all others go to `Shapes.faceShapeOccludes`. Two blocks of the same state whose top and bottom
are open and which take no light can be passed without looking.

**Theorem 2 (chunks from the server, `UnpackedChunk`).** Packets are handled in the order in which they arrive, first by the network thread, then by the render thread.
The network thread now unpacks a chunk before it passes the packet on. No later packet can overtake it, and the render thread never waits. What comes before a
packet in Minecraft is still before it, only a part of the work is done by another thread. The unpacked chunk is a new object nobody else knows until the render
thread takes it. It is only taken if level and place are the expected ones and the place is empty, otherwise the packet is read as always. Block entities,
heightmaps and light still belong to the render thread.

**Theorem 3 (collisions with blocks, `CollisionSweep`).** `BlockCollisions` visits all blocks around a box and skips those that cannot matter: at a face of the enlarged
box only shapes larger than a block count, at an edge only moving pistons, at a corner nothing. `CollisionSweep` skips exactly these and blocks that never collide and full
blocks the box does not touch, by bits and by whole sections. For everything it stops at, Minecraft's own code decides. The order of the visits is the same, so
the order of the shapes is too. If a foreign mixin has a say in any method that gives a shape, in the state or the block, every block may collide (`BlockKinds`). Fences and walls are larger than a block, but stay in their column and above their floor. The faces of the enlarged box lie at
least 1e-7 outside of the box, so from the sides and from the top they cannot reach it, and only those at the bottom are asked.

**Lemma (shapes, `PlacedShape`).** `Shapes.joinIsNotEmpty` cuts each axis at all edges of both shapes, brings together what is closer than 1e-7 and looks for a piece
that is full in both. The box is one cell. A cell that shares nothing with it on some axis never gets a piece with it: where one ends, the other has not begun or
begins within 1e-7, and then both edges become one. A cell that shares at least 3e-7 on every axis always gets one, because at most 1e-7 can be lost at each end.
Everything between is left to Minecraft. `PlacedShape.collide` is `VoxelShape.collideX` with the same sums, tolerances and layers. Which cell of a layer is found first
does not matter, the answer only depends on the layer.

**Theorem 4 (entities nearby, `NearbyEntities`).** `EntitySectionStorage` keeps the names of all sections in a sorted tree and walks through the part between the first and
the last possible x. The names in question are known, so they can be looked up instead. The tree sorts by the bits of the name: x, then z, then y, negative values
of z and y after the positive ones. `NearbyEntities` counts in that order.

**Lemma (solid entities).** `Entity.canCollideWith` is false unless the other one answers `canBeCollidedWith` with true, and `Entity` itself answers false. So only
classes that override it count (boats, shulkers), and each section counts them. If there are none around, the list of collisions is empty. Entities that override
`canCollideWith` always take Minecraft's way. If another mod changes one of the two methods in `Entity`, everybody counts or everybody takes that way. With NeoForge this is left out: other
mods can add solid parts of entities there, which are in no section.

**Lemma (fluids).** If no section touched by an entity has a fluid in its palette, `updateFluidHeightAndDoFluidPushing` finds none, stores the height zero and
returns false. A height that is not there reads as zero, so it is only stored if another one is still there.

**Theorem 5 (places for villagers, `PoiColumns`).** `PoiManager.getInChunk` asks all sections of a chunk from bottom to top and drops the empty ones. Once a chunk has
been read, sections only ever get content in `getOrCreate`. Both places mark it, so the marked sections in the same order are the same result. Chunks that have
not been read yet go Minecraft's way, which reads them.

**Lemma (`VillagerRoutine`).** The behaviors of a brain change only in `addActivityAndRemoveMemoriesWhenStopped` and `removeAllBehaviors`, and both forget the list. The list
has the order of the maps, and whether an activity is active is asked at the same moments as before.

**Theorem 6 (particles of biomes, `BiomeAmbience`).** `ClientLevel.doAnimateTick` asks for the biome of a place only to let its ambient particle appear, and does nothing
if the biome has none. The biome it gets is one of a chunk that has arrived, or the one for places without a chunk. If none of these ever had such a particle, not
asking makes no difference, not even to the random numbers. The answer only ever changes from "none" to "some", in both places where biomes arrive.
Who hears of them is Minecraft's own `ClientChunkCache`. If a mod replaces it by another class, everything is asked as before, here and in theorem 9 and the lemma about rain.

**Lemma (cubes).** A full block at a whole position is one filled cell from p to p + 1 on each axis. Put into `VoxelShape.collideX`, all searches for an index become
two comparisons per axis, with the same tolerance of 1e-7 and the same roundings. `BlockColliders` makes the same list of shapes as `Entity.collectColliders`. A block
that is a full one for everybody asks neither for the entity nor for the shape of the box, so both are only made if another block comes up.

**Lemma (golems).** `DefendVillageTargetGoal` looks for pairs of a villager and a player that are both near. Without a player near there is no pair.

**Theorem 7 (tags, `TagBits`).** Minecraft keeps one object per tag, and as long as a block is in that tag, it holds on to that object. So a number written into the
object says the same as its name. Objects made in another way have no number and are looked up by name, and so are all tags of a block that has such a one.

**Theorem 8 (chunks asked for, `RecentChunks`).** `ServerChunkCache.getChunk` remembers four chunks and does everything else again: it gives the chunk a ticket for this
tick and waits for a chunk that is already there. Doing that twice in the same tick changes nothing, the ticket is the same one with the same tick. So a chunk
that has got its ticket in this tick can be handed out again, until the tick is over or the levels of chunks change, which is where Minecraft forgets, too.

**Lemma (light, `SectionBytes`).** The light engine keeps a byte per section and treats zero as "not there". `SectionBytes` is a map with the same answers.

**Theorem 9 (colors of sky and fog, `SkyColors`).** `CubicSampler` adds up the colors of 6 x 6 x 6 biomes around the eye, with weights that only depend on the place
within the first of them. Which biomes these are only changes if the eye gets to other ones, or if a chunk near it comes, goes or changes. The color itself is asked
for in every frame, once per different biome, with Minecraft's own function. The additions and their order are the same, so the result is the same to the last bit.

**Lemma (rain, `RainBiomes`).** Where it rains, Minecraft searches for the biomes of 21 x 21 columns at the height of the eye in every frame. `BiomeManager.getBiome` only
depends on the place, the seed of the level and the biomes of 2 x 2 x 2 cells with a side of 4 blocks. Along x these are the cells `(x - 2) >> 2` and the one after it.
One of them lies in the chunk from 0 to 15 if and only if x is between -2 and 17, and the same goes for z. So if a chunk comes, goes or changes, it is enough to forget
its own columns and those up to two blocks around it. If the eye gets to another height, all of them are forgotten.

**Theorem 10 (reading and saving sections, `SectionPacking`).** To save a section, Minecraft gives every block the number of its state in a new palette. Asking twice for
the same state gives the same number, so asking once per old number is enough. A section with a palette of one value has nothing but zeros in it, which are not
saved. When a section is read, its blocks are counted by state and the counts are added up, so it does not matter in which order they come. If a palette gets too small, Minecraft moves all blocks to a
larger one, and asks both palettes about every block. The new one numbers blocks in the order in which it hears of them, which is the same if it is asked once per old number, whenever that comes up for the first time. In a section with a single
block, which every new one is before its first stone, that block gets the number 0, and the new storage is full of zeros. If it gets another number, everything is written as usual.

**Lemma (rays).** `BlockGetter.clip` asks each block on the way for its shape and its fluid and takes the nearer hit. If the block is air, its shape for this ray is
empty and it has no fluid, both answers are "nothing", which is what we say without asking further.

**Lemma (sections of one block).** A palette of one value gives that value for every place, so the place need not be computed.

**Lemma (goals, gates and teams).** A goal cannot have a flag of an empty set. `GateBehavior.tickOrStop` runs the running behaviors in their order and then stops if
none is running afterwards; `VillagerRoutine.tickRunning` does the same in one loop each. Without any member of a team, the team of everybody is null.

**Lemma (fire, `SurroundingBlocks`).** `Entity.move` ends with the question whether fire or lava is near. If there is none, an entity that does not burn gets back all it can
take, and one that burned before this move and is wet now hisses. If it did not burn and has all of that already, both answers leave everything as it is, and
nothing is asked. This is the case for nearly everybody in nearly every tick.

**Lemma (walls).** "Is there such a block in the box" does not depend on the order. If a block near the eyes suffocates, Minecraft's own code runs and compares the
shapes.

**Lemma (region files, `BufferedOutput`).** The bytes and their order are those of Java's `BufferedOutputStream`, only the lock is missing. One thread writes a chunk, and
nobody else has the stream.

**Theorem 11 (chunks that go, `SingleRound`).** In every tick with time left, Minecraft works through the chunks that nobody needs anymore. If one of them is still needed to make a new chunk next to it, its task lines up again at the end of the same
queue, and Minecraft goes on until the queue is empty or the tick is over. So a single chunk like that takes all the time there is, 50 ms in every tick, and the server thread has none left for the steps that would finish the new chunk. With `SingleRound` everybody who
is in the queue at the beginning of the tick gets one turn, those who line up again get the next one in the next tick.

*Nothing happens that could not happen in Minecraft.* How long its loop runs depends on a clock. Each run with `SingleRound` is one where the clock stops the loop after the first round, which Minecraft has to be ready for, because a tick may have no time left at any moment.
Everybody still gets a turn in every tick, in the order of the queue. When a world is closed or saved completely, no tick is running, and Minecraft waits until everybody is done. ∎

**Theorem 12 (places where mobs may appear, `SpawnDraws`).** For every chunk and every kind of mob that may appear, Minecraft draws a place: x and z from 0 to 15, then y from the bottom of the world to one above the highest block of that column. If y is at the
bottom, or the block there conducts redstone, nothing else happens. Otherwise it draws on and maybe lets mobs appear. `SpawnDraws` draws the next few places of a chunk at once, without touching the generator, and brings all their blocks into the cache together.
Memory answers several questions at a time, but only if nobody waits for one answer before asking the next. When Minecraft wants to look at the next place and `SpawnDraws` knows that nothing happens there, the generator is moved on to where it would be, and that is all.

*The places are the same.* A draw depends on the state of the generator, the chunk and its heights, and not on the kind of mob. The generator is x → 25214903917 x + 11 mod 2^48, `SpawnDraws` computes with the same numbers, and three or more steps later is the start of
the next draw. Before a place is used, the state for which it was drawn is compared with the one the generator has now. If somebody else has drawn in between, they differ, and `SpawnDraws` starts again from there. *Nothing happens at the same places.* Blocks and heights
only change once Minecraft does something. After every place where it does, and at the beginning of every chunk, `SpawnDraws` forgets what it has. *Nobody notices.* If a place is not quiet, the generator has not moved, and Minecraft's own code draws and asks once more. The
check for two threads at the same generator stays: the new state is only written if the old one is still there. If another mod changes how a place is drawn or what happens there, or the world has another generator, Minecraft's own code always runs. ∎

**Lemma (first the ground).** `isValidSpawnPostitionForType` asks whether the biome or a structure lets this mob appear here and then whether it could stand here. Both only look, and the answer is yes only if both say yes. So the ground may be asked first, which is close by and says
no for nearly every place in the air. Only after both Minecraft draws again.

**Lemma (again the same chunk).** `LocalMobCapCalculator` lives for one tick and never changes the list of players near a chunk once it has made it. So the last list may be kept. `PersistentEntitySectionManager.canPositionTick` only changes its answer in `updateChunkStatus`.
Answers kept until then are the ones the map would give.

**Theorem 13 (where water can go, `FluidFlow`).** When water or lava flows, Minecraft works out for the block below and for each of the four sides how much of it would stand there (`getNewLiquid`), which asks up to six more blocks. Only then does it ask whether it can go
there at all. In a new chunk nearly every fluid that ticks has only stone and full water around it. So `FluidFlow` asks first and leaves out the amount where the answer is no.

*To the sides.* `getSpread` uses the amount in two places: it hands its kind to `canPassThrough`, and it notes it down if that says yes. `canPassThrough` says no if the block there is a source of the same fluid or if a wall is in between, whatever the kind is. *Down.*
`canSpreadTo` says no if a wall is in between, whatever the kind is, and so does `isWaterHole`, the only other one that gets it. In both cases nobody sees the amount. *Nobody misses the question.* `getNewLiquid` only looks. On NeoForge it asks other mods whether a source may
form, and the answer is thrown away together with the amount. This holds for Minecraft's own water and lava, as long as no other mod changes `getSpread`, `spread`, `canPassThrough`, `canSpreadTo` or `isWaterHole`. ∎

**Lemma (walls between fluids).** `canPassThroughWall` keeps its last 200 answers in a map. `Shapes.mergedFaceOccludes`, which it asks otherwise, says yes at once if one of the two shapes is the full block. If both are empty, it cuts both away and asks whether a full block
has anything that nothing covers, so it says no. Both are quicker to see than the map can be asked. Blocks whose shape depends on the place never use the map, and their shapes are asked the same way.

**Theorem 14 (saving chunks, `LazyTag`).** To save a chunk, Minecraft packs the blocks and biomes of all its sections on the server thread, into the tag that another thread compresses and writes into the file. Nine tenths of the time go there. `LazyTag` only copies
the containers on the server thread. The tag gets their content when somebody looks into it for the first time, which is the thread that writes the file.

*The same content.* What packing gives depends on the container alone, on the lists of blocks and biomes, which do not change while a world is loaded, and on nothing else. The copy has the same numbers and the same palette in the same order, and nobody else
has it, so it still is what the chunk was when it was saved. *Nobody can tell.* Everything a `CompoundTag` does goes through its map, and each question to that map waits until the content is there. So another mod that looks into the tag on the server thread gets
the content there and then, as before, and whoever puts something into it puts it into the same map. Several threads that look at once get one content, made once, under a lock, and the work under it waits for nobody. *Errors.* If packing fails, the thread that
writes the file gets the error, and Minecraft reports it as a chunk that could not be saved, as it does otherwise. ∎

**Theorem 15 (ticks that wait, `DueTicks`).** Each chunk has a queue of the ticks that are due later, those from its file that nobody has queued yet, and a set of all their places, so that no place gets the same tick twice. For the set, Minecraft makes another tick of
each one in the file. Water in new land asks for a few hundred per chunk, and most chunks are too far away for anything in them to tick. `DueTicks` fills the set when somebody asks it for the first time.

*The same answers.* As long as nobody has asked, nothing has been added or taken away: `schedule`, `poll` and `removeIf` all ask the set. The only thing that may have happened is `unpack`, which moves the ticks from the file into the queue and leaves the set alone.
So the places of queue and file together are those Minecraft put into the set at the beginning. `poll` and `removeIf` take the tick out of the queue before they ask. If its place is there only once, it is missing in the new set, and taking it away changes nothing.
If it is there twice, it is in the set and then taken away, as in Minecraft. After the first question it is the same set with the same calls. ∎

**Theorem 16 (biomes far from any border, `SingleBiome`).** The biome of a block is that of one of the eight corners of a cell of 4 x 4 x 4 blocks around it. Which one it is depends on the seed, and Minecraft computes eight distances for that, each from ten large multiplications. If the biome
is the same at all eight corners, the choice does not matter.

*The same biome.* The corners are the points (x, y, z) and their neighbors in the grid, with x = floor((block - 2) / 4) and so on. Minecraft asks the chunk of the chosen corner, which moves y into the world and asks the container of that section. `SingleBiome` asks the containers of all
sections with a corner in them, at most eight in four chunks. If the palette of a container is one for a single value, everything in it has that value. If all of them have the same one, so has the chosen corner. *Without side effects.* `SingleBiome` only uses chunks that are
completely there, and it asks for them in the way that never loads anything and never waits. For such a chunk, Minecraft's question for the step `BIOMES` leads to the same sections. If one is missing, if there are several biomes or if another thread asks,
Minecraft computes the distances. The same if another mod changes `getBiome`.

*New land.* Minecraft writes the biomes of a new section into a container whose palette already has the biome of an empty world, so it needs two entries and 64 bits even if there is only one biome. `SingleBiome.simplify` looks at all 64 cells once they are filled. If they are the
same, the section gets a container for a single value with that biome. Every question to it has the same answer, and saving it gives the same result, because Minecraft makes a new palette out of the values that are there. Chunks from a file have had such containers all along. ∎

**Theorem 17 (saving while the game runs, `IdleSaving`).** In every tick with time left, Minecraft goes through all chunks there are and saves up to 20 that have changed, each one at most every ten seconds. Nearly always there is nothing to save, but to find that out it has to look at
thousands of chunks. With 69000 of them the time until the next tick is not enough, so it begins again in every tick, never gets to the last ones, and nothing is left of the time. With `IdleSaving` a search looks at 1000 chunks per tick at most, goes on in the next one where it stopped, and once it has seen
everything it rests for four ticks.

*Nothing happens that could not happen in Minecraft.* The search only runs while the tick has time left. What `IdleSaving` leaves out, Minecraft leaves out in ticks without time, which happens on every server that is busy, and nothing else in those ticks depends on it. *Nothing is lost.* A chunk that has changed keeps
its mark until it is saved. A search goes through the names of all chunks there were when it began, and asks for the chunk of each name as it is then. If one has gone, it was saved on its way out. Who came later is there for the next search. So every chunk has its turn after a fifth of a second and a tick for each thousand chunks, four seconds with a view of 128,
and one more for every 20 chunks with changes, as in Minecraft. That is less than the ten seconds that Minecraft waits before it saves a chunk again. Chunks that go, and everything when the world is saved as a whole or closed, take other ways: those save each chunk before this search is asked. ∎

**Theorem 18 (loading chunks, `PreparedTag`).** Reading a chunk from its file ends on the server thread, which makes the containers of all its sections out of tags. The thread that has just brought the tag up to date has them in its cache and nobody waits for it. With `PreparedTag`,
that thread makes the containers and leaves the result with the tag of each section, where the server thread picks it up instead of making it again.

*The same containers.* What comes out only depends on the tag and on the lists of blocks and biomes, which do not change while a world is loaded. The result goes along as it is, together with its errors, so they are reported at the same place and in the same order as before. *Nobody else
has them.* The tag gives each result away once. Whoever asks again gets a new one, made there and then, and so does everybody after somebody has put something into the tag of a container. On the way from one thread to the other, only a check for the status looks at the tag of the chunk. *Nobody notices.* The tag still has the same content for everybody who looks into it. If making the result fails with an exception, nothing is left with the tag, and the
server thread fails as it always did. If another mod changes how Minecraft reads a chunk, nothing is prepared. ∎

**Lemma (reading ahead, `ChunkPrefetch`).** In every tick Minecraft goes through all chunks near players in a random order, so nothing about the next one is in the cache. Each step from the chunk to its heights, sections and containers waits for memory. `ChunkPrefetch` goes through the same
list in the same order and hands out the same chunks. Before every sixteenth one it reads what the next sixteen consist of, one step for all of them at a time, so that memory answers many questions at once. It reads fields that are there already and writes nothing, not even
the heights that would be computed if somebody asked for them, and it uses nothing of what it reads. Which chunks it reads depends on the players nearby, a question that Minecraft asks for each of them anyway. So all that changes is what the cache contains. ∎

**Theorem 19 (which chunks tick, `TickingChunks`).** At the beginning of every tick Minecraft goes through all chunks it knows and asks each one for its *future*, to find those that tick. Around everything that ticks lies a wide ring of chunks that do not, and each question waits for memory
several times. A world that nobody is in has 841 of them, and 25 tick. `TickingChunks` keeps a list.

*The same chunks.* A chunk is in Minecraft's list if it is in the map and its future for ticking has a chunk. Only `ChunkHolder.updateFutures` gives it another future than the one for "not there", and takes that one away again. At its end the holder enters or leaves the roster. The future
may still wait for something then, so it is asked in every tick until it has a chunk. After that its answer stays the same, because a future only ends once. Every holder whose future is not the one for "not there" is in the map: levels change in `runAllUpdates`, which ends with
`updateFutures` for all that changed, a holder only leaves the map once its level says that nobody needs it, and `tickChunks` comes right after the map has been brought up to date. *The same order.* The map keeps the order in which its entries came, copies of it as well. Whenever a holder is
put into it, it was not there before, so it goes to the end, and gets the next number. The roster is sorted by these numbers. The order matters, because Minecraft shuffles the list with its random numbers afterwards. *The same list.* Everybody gets a new one with the same pairs of chunk and
holder. A pair has no memory, so it can be used again. If another mod changes one of these methods, Minecraft goes through all of them as before.

*Those with news.* At the end of the tick Minecraft asks every chunk of the list whether blocks or light have changed, and tells the players. Only `blockChanged` and `sectionLightChanged` note down a change, and with `TickingChunks` the holder says so. A holder without a note would have done nothing.
The list is still the one from the beginning of the tick: who left since then is told about, who came is kept for the next tick. The changes of a chunk go out in one piece, only the order of the chunks is another one, and since the list was shuffled, any order can happen in Minecraft, too. While
the game is frozen it is not shuffled, and then the order is the same: that of the map. ∎

**Theorem 20 (waiting for the next tick, `TickWait`).** Between two ticks the server looks ten times per millisecond whether there is something to do, 500 times per tick of a server that has nothing to do. With `TickWait` it sleeps until the next tick begins or somebody wakes it.

*Nobody waits for longer.* While the server waits, it runs tasks, brings the levels of chunks up to date and starts the work on light. Whoever has a task for it puts it into the queue of the server or of a world, and both wake the thread afterwards. If that happens after the server has
looked and before it sleeps, it does not fall asleep: Java remembers the call. Levels change because of tasks or in the tick, so on the same thread. For light, the first entry in an empty list wakes whoever looked last, and so does an update that leaves something behind, after it has said that there may be
another one. In between an update is on its way, which takes everything with it. *When the tick begins.* The end of the sleep is the moment that Minecraft compares with, by the same clock, so it is no later than before. In the game that clock is not the one of Java: it begins with the window, and whoever mixes them up never sleeps. *Others.* Work of another mod that nobody announces is found after 5 ms at the latest, in a tenth
of a tick. Everything that waits for something else than the next tick still looks as often as before. ∎

**Theorem 21 (chunks far from everybody, `PlayerProximity`).** A chunk only lives if mobs may appear in it and a player who is not a spectator is closer than 128 blocks. To find out, Minecraft looks into two maps, and then at the players. `PlayerProximity` looks at the players first. Nobody moves
meanwhile, and all three questions only look, so the order does not matter: if there is no such player, the answer is no. `PlayerProximity` has the same players as Minecraft's map, because it learns of everybody who is put into it or taken out, and it calculates the same distance in the same order
of operations. If somebody is close, Minecraft's own code runs. The same if another mod changes the distance. ∎

**Theorem 22 (chunks at hand, `RecentChunks`).** Whoever asks the server for a chunk gives it a ticket for this tick, even if it has been there all along. With every tick, thousands of tickets are made and thrown away again. If the chunk has a level of 32 or less,
which means that blocks tick in it, `RecentChunks` hands it out without one.

*The levels stay the same.* The level of a chunk is the least of what its own tickets say and one more than the levels of its neighbors. A ticket for a question says 33 or more. The chunk has at most 32 for another reason, and each neighbor at most 33 because of that. So the ticket never
decides about any level as long as that reason is there, and once it is gone, the level is above 32 and questions give tickets again. What remains is a jump: if somebody leaves so fast that the level goes from 32 to above 33 at once, the ticket would have kept the chunk for one more tick, in
which nothing in it moves. When exactly such a chunk goes depends on the time that is left in a tick anyway. *The chunk is the same.* Minecraft waits for the future of the step `FULL`, and `RecentChunks` only takes a chunk from it that is done. *Structures.* Before a finished chunk, all earlier steps
answer with a wrapper around it, and that one asks the chunk itself for starts and references. *Whose turn it is.* The chunks that `tickChunks` goes through tick, so they have such a level, unless levels have changed since it began. Then the cache was emptied, `RecentChunks` counts
that, and hears of no more chunks. ∎

*From 1.21.11 on* a chunk has two levels, one for being loaded and one for being simulated. The ticket for a question only counts for the first one (`TicketType.UNKNOWN`), and a world does not stay awake because of it. So the argument above holds for the first level, and the second never knew about the
ticket. `RecentChunks` counts how often tickets get older, because the number that 1.21.1 has for that is gone. Whose turn it is does not matter there, because only in 1.21.1 `tickChunks` hands its chunks in.

**Theorem 23 (random ticks, `BlockKinds`).** In every section with a block that may do something, three blocks are hit in every tick. If neither the block nor its fluid reacts to that, nothing happens. Both only depend on the state, and `BlockKinds` remembers for each number of a palette whether one
of them reacts, until the palette is another one or has grown. If nothing happens, the loop gets air instead of the block, and air does not react either. Which places are hit does not depend on the blocks. If another mod changes the loop, it gets the block. ∎

**Theorem 24 (the nearest player, `NearestPlayers`).** For one place in a chunk, Minecraft looks up to twelve times who is closest to a place next to it, and asks each player whether he is a spectator and where he is. Until a mob is made, there is only Minecraft's own code in between, and it only looks. So
the players and their places may be written down once. The distances are calculated in the same order of operations, and of two equal ones the first counts. Before a mob is made, `NearestPlayers` forgets everything. If another mod changes who is found or how far away somebody is,
Minecraft asks everybody each time. ∎

**Theorem 25 (pieces of a structure).** A structure can decide which mobs appear in its pieces. To find out whether a place is in one, Minecraft goes through all pieces, and a trial chamber has hundreds. The box of the whole structure is made of the boxes of all pieces and
may only be larger, so a place outside of it is in no piece. The pieces of old structures like the swamp hut move once more when they are built, after the whole box is known. So this only holds for structures out of a jigsaw, whose pieces lie still from the beginning. ∎

**Theorem 26 (sections with random ticks, `RandomTickSections`).** In every tick Minecraft asks all sections of a chunk whether a block in there may react to a random tick. Few do, but each question reads a section from somewhere else in memory, 24 per chunk. `RandomTickSections` keeps one
bit per section.

*The same answer.* The answer depends on two numbers in the section. Minecraft only changes them in `setBlockState` and `recalcBlockCounts`. The first one leaves them alone if the old and the new block agree on whether they react and on whether they hold a fluid. In all other cases the section tells its chunk, and the next question
asks all of them again, even in the middle of a walk through them, because a random tick may have changed a section further up. A chunk keeps the same sections for as long as it lives, and learns of them when it is made, before anybody ticks it. *Others.* If another mod changes the class of the section, all are asked as before. One
that reaches into the numbers from somewhere else is found out after 64 ticks at the latest. ∎

*From 26.1 on* `setBlockState` counts a fluid only if random ticks change it, so there the two blocks have to agree on that and not on whether there is a fluid. Lava in place of water changes the number, and both are fluids. `RandomTickFluidsTest` puts any block in the place of any other.

**Theorem 27 (loading structures, `PreparedTag`).** A chunk in which a structure starts has all its pieces in its tag. To make them, the server thread reads the template of each house or ship out of the game's files, when somebody needs it for the first time, and brings it up to date. Whoever joins next to a village waits for that. `PreparedTag` does it where theorem 18 makes the containers.

*The same starts.* What comes out depends on the tag, the seed, the registries and the templates. The first three do not change while a world is loaded. The templates change if somebody reloads the data packs in between. Then the pieces are the old ones, as in every chunk that was loaded just before. *Any thread may do it.* When Minecraft makes new land, its threads in the background make the same pieces and
ask for the same templates, and the map for those is made for several threads. *Once.* Each start is given away once, like the containers, because the server counts in it how many chunks refer to it. If nothing comes out, Minecraft has reported why, and the server thread gets the same nothing without a second report. Names that no structure has are left for the server thread. If making a start fails with an exception, too.
*Nobody waits longer.* The server thread only gets a chunk once all its templates are there. It could only meet another thread that is reading the same template if it needed it for something else, and then the rest of the work is all it waits for. If another mod changes how structures are loaded, nothing is prepared. ∎

*From 1.21.11 on* a chunk is taken apart in the background (`SerializableChunkData.parse`) and put together on the server thread (`read`), but its structures were still loaded in the second half. There all starts of a chunk are made by Minecraft's own method at the end of the first half and wait next to the
tag they came from. The server thread takes them once, and after that or without them it loads them itself. Names that no structure has are reported by the thread in the background instead.

**Theorem 28 (saving after the tick, `IdleSaving`).** Minecraft searches for changed chunks in the middle of the tick, and whoever flies through new land leaves hundreds of them behind. Packing up to 20 of them takes milliseconds, and everything that comes later in the tick waits, up to the packets for the players. With `IdleSaving` the same search runs as
soon as the tick is over.

*Nothing is lost.* The search is the one of theorem 17, with the same limit of 20. It runs at most once for each tick that would have searched, and only until the next tick is due, so no tick begins later because of it. If the tick took too long there is no search, and the chunks keep their marks. But in the middle of such a tick Minecraft may still have had some time. So after five of them in a row the search runs all the same, for 20 chunks at most, which Minecraft would have saved in the first one already. *What is saved is right.* A chunk is
packed on the server thread between two ticks, where Minecraft saves the chunks that go. The file then has the state at the end of the tick instead of one from its middle. *Whoever copies the world may.* If somebody switches saving off later in the same tick, there is no search after it. Saving the whole world and closing it save each chunk on their own. If another mod changes
this search, it stays where it was. ∎

**Theorem 29 (tickets around players, `PlayerReach`, `PlayerTickets`, `DistanceQueue`).** Every chunk near a player gets a ticket, the closest ones first. Minecraft works out how far each chunk is from the next player by passing distances on from chunk to chunk, always up to 32 chunks, however far the players see. Whoever crosses the border of a chunk changes about half of these 4225 numbers,
and each change is a message to the thread that sorts the queue. `PlayerReach` goes through the edges only.

*Closed form.* Passed on in all eight directions with one more each time, the number of a chunk is the smallest of max(|dx|, |dz|) over all places with players. A chunk has a ticket if this is at most the view distance *v*, so the tickets fill the union of the squares around these places. If the places or *v* change, a chunk can only come to the union
if it is in a square that is new or has grown, and only go if it is in one that is gone or has shrunk. `PlayerReach` goes through these squares, leaves out what the old or new square with the most in common covers, and asks all others that are near about the rest. Of several new squares, the first one with a chunk reports it. So every chunk that comes or goes is found once, and
nothing else. Who walks into the next chunk gets one row of 2*v* + 1 chunks and loses one.

*The same queue.* A chunk that comes gets into the queue at its distance, one that goes leaves it and gives its ticket back, with the same messages as in Minecraft. The distance of a chunk only matters while it waits for its ticket, and only the thread of the queue asks for it. So this thread gets the squares as they are now, works out the distance of every chunk that comes in, and once after each change those of all that still wait. If
several changes come before it has got round to that, the last one is enough. Minecraft sends the distance along instead, and a later change may overtake the chunk it is about, which then waits at the old distance. Chunks at the same distance come in any order in Minecraft as well, that of a hash set. Minecraft compares each chunk with the distance that the thread of the queue has noted last. If two changes come before that thread has run, some chunks miss their ticket until the player moves again. `PlayerReach` compares with what it has said itself, so every chunk gets one. *`DistanceQueue`* is Minecraft's queue with a note of the distance at which each chunk waits. There is never more than one, so whoever takes a chunk out
looks there instead of at each of the 47 distances.

*Further than 32 chunks.* The queue has 129 distances. Up to 32, every player gets what the server allows, whatever they ask for, as in Minecraft. Further out Minecraft has no answer, and a chunk that nobody sees would only cost time and memory, so there each place reaches as far as whoever stands there and sees furthest. The squares may then differ in size, and everything above holds with "in the square" instead of
"at most *v* away". If another mod changes the queue or how distances are passed on, Minecraft does it as before, up to 32. Minecraft tells the players the distance from the settings, even if that is more than its worlds give. Beyond 32 the worlds take it over first, and the players hear what came of it. ∎

*From 1.21.11 on* there are two tickets per player: one for what is close enough to tick, which stays with Minecraft, and `PLAYER_LOADING` for what is only loaded, which is the one of this theorem. The queue belongs to a `ChunkTaskDispatcher` with the same three kinds of messages in the same order
of importance: distances, chunks that go, chunks that come. `PlayerTickets` sends its sorting between the last two. A task there says nothing about its place, so a queue only holds lists with something in them, and a chunk that is let go without being thrown out has nothing to clean up. Everything else is word for word the same,
and `PlayerReachTest` compares it with the tracker of each version.

**Theorem 30 (what a player sees, `ViewEdges`).** When a player crosses the border of a chunk, Minecraft asks for every chunk in both circles together whether it is in the old and in the new one: (2*v* + 4)² questions, 67600 at 128 chunks. `ViewEdges` asks row by row. *An interval.* With *i* and *j* as the distances in both directions, less one but never negative, a chunk is in the circle if min(*i*, *j*)² + max(0, max(*i*, *j*) − 1)² < *v*². Both
terms only grow with *j*, so a row of the circle has no holes and is as long to one side as to the other, and since they grow with *i*, too, the rows only get shorter towards the edge. So one walk along the edge finds the length of all rows, with Minecraft's own question, and a row of both circles together consists of a stretch that is in both, which `ViewEdges` leaps over, and of the rest. *The same calls.* Rows and the chunks in them are in Minecraft's order. ∎

**Theorem 31 (tickets that end).** In every tick Minecraft looks through the tickets of all chunks for those whose time is up, and takes chunks without any ticket out of the list. Only types with a time limit can end: after a teleport, through a portal and a few more, never those of players. Every ticket gets into the list through `addTicket`, which notes the chunk if there is a limit. A set without tickets
only ever appears in `getTickets`, which makes it, or when somebody takes out the last one, and then it leaves the list at once. `getTickets` notes the chunk whenever it hands out an empty set. So all chunks at which Minecraft would do something are among the noted ones, and its own code goes through these instead of all. A chunk is forgotten once it has neither a limit nor an empty set. If another mod changes
when a ticket ends, Minecraft looks through all of them. ∎

*From 1.21.11 on* the tickets are in a `TicketStorage`. It starts empty, those from the file wait in another list and come in through `addTicket` like all others. There is no `getTickets` that makes a set, and a chunk leaves the list together with its last ticket. So `StaleTicketsMixin` only notes chunks with a ticket that has a limit, by the same
list that the storage has. If that list is not the one of the chunk any more, the old one is empty and the new one has had no ticket with a limit so far, or it would have been noted. `removeTicketIf` does the work for others as well, when a world closes for example, and for them it goes through all chunks as before. ∎

**Theorem 32 (heights that are there).** Minecraft looks for the heights that a stored chunk does not bring along by going down every column until it has found them all. Mostly none is missing, and then it still goes through the air to the first block of all 256 columns. In `primeHeightmaps` a found height is written if its kind is in the set of missing ones, and nothing else is. With an empty set nothing is written, no
map is made, and asking a chunk for a block changes nothing. So the search can stay out. ∎

**Theorem 33 (whose turn it is, `LivingChunks`).** Around a player who sees far, blocks tick in every chunk in view, but mobs appear and plants grow only within 128 blocks. Minecraft puts all chunks that tick into a list, shuffles it, and asks each one whether somebody is close: 66000 at 128 chunks, about 200 of which are. After shuffling, each question waits for
memory. `LivingChunks` finds those that are close first and shuffles only their numbers.

*The same chunks.* Nobody moves while the list is made and gone through, so it does not matter when the question is asked (theorem 21). The middle of a chunk is closer than 128 blocks to a player at *x* only if 16*c* + 8 is between *x* − 128 and *x* + 128, so *c* is at most 8 away from the chunk the player is in. `LivingChunks` compares
the places of all chunks with this first, eight at a time and without looking at the chunks, and asks Minecraft's question only for those that are left. For all others Minecraft's condition is false, and then it does nothing with them. *The same order.* Shuffling is a row of swaps, and which places are swapped depends on the size of the
list and the random numbers only, not on what is in it. `LivingChunks` does the same swaps with the same random numbers in a list of numbers, where everybody who is far away is a zero, and takes what is left in this order. The generator has the same state afterwards. *The list itself* stays as it was and is still right in the next tick
if nobody has come or gone. At the end of the tick, chunks with news come from `TickingChunks` (theorem 19) and not from it. If another mod has a say in this loop, in how lists are shuffled or in the distance, Minecraft does it itself, and so it does in a world where a mod for NeoForge has made chunks tick without a player. ∎

**Theorem 34 (wrapped chunks).** Whoever makes new land next to a finished chunk gets that one inside a wrapper. Every finished chunk has one for as long as it is loaded. Minecraft fills it with 24 empty sections, 48 containers in all, that nobody ever sees. With Damascium it holds the sections of the chunk inside.

*Nobody reads them.* The field is protected. Apart from the constructor, two methods look at it, `getSections` and `getNoiseBiome` in `ChunkAccess`, and the wrapper has its own of both, which ask the chunk inside. Everything else goes through `getSections` and `getSection`. `WrappedTest` looks for this in Minecraft's own classes. *Even if somebody does:* another mod
that reads the field finds what `getSections` answers, and not air as before. The array of the chunk inside is copied, its sections are not, and a chunk keeps its sections as long as it is there. ∎

*From 26.2 on* a third method looks at the field, `collectBiomesInPalette`, and the wrapper has none of its own. Where new land grows next to a finished chunk, Minecraft therefore hears of the one biome that empty sections have, plains, and not of those inside. What may grow
there depends on it, so the answer has to stay as it is. `BiomePaletteMixin` gives the wrapper such a method. *It is the same answer:* the 24 sections come from the factory of the world, which fills them with its default biome, and nobody writes to them.
All their palettes together are this one biome, and that is what the method adds. ∎

**Theorem 35 (places around the player, `AmbientDraws`).** In every tick `ClientLevel.animateTick` draws 1334 places near the player, with six random numbers each, and lets the block there and its fluid give off particles or sounds. If neither can, nothing happens there but the drawing.

*The same place.* `AmbientDraws` starts with the state of the generator and draws the same six numbers in the same order (`LegacyRandom`). *Nothing happens.* What `Block.animateTick` itself does is nothing, so only a class with a method of its own can give off something, and
without a fluid nobody asks one. After these two Minecraft looks for the marker of a barrier or a light block, but only for somebody who holds one, and for the particles of the biome, which theorem 6 rules out. If any of this may be, Minecraft does everything itself, from the state that the generator had. *The same afterwards.*
A place that is left out moves the generator to the state after the six numbers, so whoever draws next gets what they would have got. *The blocks.* `BlockKinds` keeps the answer in the bits of each state and each palette. A palette may still name blocks that are gone, then Minecraft looks once more than necessary. Outside of the
world and in chunks that are not there is only air. If another mod changes `doAnimateTick` or `Block.animateTick`, nothing is left out. ∎

*From 1.21.11 on* theorem 6 is not needed, because `BiomeParticles` asks the section at the drawn place for its biomes (`mayHaveParticles`). There Minecraft puts the particles together from layers: the dimension, the biome, the time of day. If the biome is the only one that has a say, a place gets
none unless its biome names some. That biome stands in the palette of the section at this height, or of the lowest or highest one outside of the world, and never is one of a neighbor, because Minecraft looks up the cell itself. A palette in which no biome names any answers for all places of the section, and
one that still names biomes that are gone only costs a question. With a layer from somebody else, or in a chunk that is not there, Minecraft goes on. In a debug world up to 26.3 blocks do not come out of the sections, but those hold the same ones. ∎

**Theorem 36 (heights of new chunks, `HighestBlocks`).** Before a new chunk gets its trees, Minecraft looks for the highest block of each column that counts for each of four maps: it goes down block by block and asks about each of them. Whether a block counts only depends on its state. *Asking each palette once is enough*:
the bits of a state say for which maps it counts, and of a section in which no state counts, no block does. Going down layer by layer instead of column by column changes nothing, since columns do not know of each other, and each map still gets the first block that counts, from above. Plain air never counts, and sections with nothing but air
are left out, both as in Minecraft. Only for chunks that are exactly `ProtoChunk`, whose blocks are those of its sections, and if no other mod changes one of the two classes. ∎

## What checks this

The unit tests compare every part with Minecraft's own code on random inputs. In the game, `tools/duel.sh` with `-Dduel.check=true` lets Minecraft compute the
same thing next to collisions, supporting blocks, fluids, tags, chunks, places for villagers and colors of sky and fog. A different answer is an error in the report.
