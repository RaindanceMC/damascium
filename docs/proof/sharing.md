# Sharing: why nobody notices that several have the same blocks

Code in `sharing/`, mixins in `mixin/sharing/`.

**What Minecraft does.** Someone who plays alone runs a server and a client in one game, and both have all chunks around the player. The server writes the blocks of a chunk into bytes, the client reads them, and from then on the same numbers are in memory
twice, some 25 KB for each chunk, light not counted. At 16 chunks that is 50 MB. Whoever builds the picture, saves a chunk or sends it makes further copies, and most of them are read once and thrown away.

**Containers.** The blocks of a section are in a `PalettedContainer`. It has one `Data`: the numbers of the 4096 blocks and the palette, which says what they stand for. Numbers and palettes change in three methods, `set`, `getAndSet` and `read`, all others go
through these, make new data, or only read. `BlockRows` of Damascium writes as well.

**Theorem 1 (`SharedContainer`).** *A copy of a container that has the same data instead of a copy of them can not be told from one that Minecraft makes.* Each container notes which data somebody else has too: `copy` notes them in the old and in the new one. Whoever is
about to write compares its data with the note, and if they are the same, it first makes its own.

1. *Nobody writes into shared data.* Data become shared only by `copy`, and by a packet that notes them the same way. Every container that has them then has the note, and it keeps it until its data are others. All four places that write make new data first,
   which nobody else can know. The note is dropped then, so they are written in place from then on, and the old ones live only as long as somebody else needs them.
2. *Own data say the same.* The numbers are copied. The new palette is built like one from a file, from the list of what the old one had, and that keeps the order: number *i* stands for the same thing as before. The palette of the whole game never changes
   and stays the same object. A palette that is full asks its container for a larger one, and the new one belongs to the container that now writes. Reading never asks for that, so it does not matter to whom a shared palette belongs.
3. *Several threads.* If one thread copies while another writes, Minecraft's copy may or may not have the block that is being written, and none that comes later. Here it is the same: the note is `volatile` and there before the data are handed out, so only a
   write that had already looked at the note can still get into them, and that is the one under way. Noting and making new data exclude each other, so no note gets lost between them: while one thread notes, either the data are still the old ones, which are
   replaced afterwards, or already the new ones, which then have a note. Whoever only writes in place never waits. ∎

**Theorem 2 (`ChunkParcel`).** *The bytes of a chunk are the same if they are written later.* Minecraft writes them on the server thread when it makes the packet, and the thread of the connection copies them into the message. With `ChunkParcel` the server thread only takes
along the shared data and the number of blocks of each section, and the thread of the connection writes them. By theorem 1 they are what the chunk had when the packet was made, and `LevelChunkSection.write` depends on nothing else, except for the numbers of
blocks and biomes in the game, which are fixed. Only the server thread, which also writes the blocks, does so. Anybody else who makes such a packet gets the bytes at once. Block entities and heights are treated as before.

**Theorem 3 (`SharedChunks`).** *Whoever writes into something may exchange what is in it for something equal that somebody else has noted.* Playing alone, server and client also talk in bytes, so the client ends up with numbers of its own that are the same as those of
the server. As soon as it has a new chunk, it notes what it has by theorem 1 and tells the server about it. The server thread is the only one that writes blocks into a finished chunk. It compares its numbers and its palette with those of the client, one by
one, and takes the client's if there is no difference, with a note. Between comparing and taking nobody writes, because only this thread does. Other threads that read get the old data or the new ones, and both say the same. If the chunk has changed
meanwhile, they differ and nothing happens. Biomes stay apart: client and server have lists of their own, and they are small.

Light goes the same way, on the thread of the server that computes light, which is the only one that writes there. ∎

**Theorem 4 (`SharedLight`).** *The same holds for light.* The light of a section is a `DataLayer` with 2048 bytes, or with one number if it is the same everywhere. It only changes in `set` and `fill`, and whoever asks for the bytes themselves with `getData`
might write into them. The bytes are what is shared. `set` asks for them with `getData`, and that makes own ones first if somebody else has them, for `set` as well as for other mods. `fill` drops them. Four places in Minecraft and one in Damascium only read:
the packet, the file, the light below the last section, and whoever builds the picture. They get the shared ones. If the light is the same everywhere, they get bytes that are there once for the whole game. ∎

**Theorem 5 (full light).** *A layer that has 15 everywhere needs no bytes.* `get`, `set`, `copy` and `getData` of `new DataLayer(15)` answer the same as those of a layer with 2048 bytes of 255. Minecraft asks a layer for two more things. `isEmpty` is false for both.
`isDefinitelyHomogenous` is asked only by `repeatFirstLayer`, which returns 15 everywhere either way. This does not hold for a layer of zeros: `isEmpty` tells them apart, so they keep their bytes. ∎

**Theorem 6 (`UniformSections`).** *Containers with one and the same thing everywhere may have the same `Data`.* Such data are a storage without numbers and a palette with one value. All a container ever asks them for is that value, its number in the list of the game, and how
many places there are. `UniformSections` compares all three before it hands them out, so the answers are the same. Each container that gets them has a note by theorem 1, so whoever writes makes its own first, and those ask their own container for room. The palette that all share
belongs to no container and never has to grow. A write that comes past all four places would end with an error instead of changing other sections. They live as long as a section has them, and hold on to no container. ∎

**When it stays the usual way.** If another mod changes one of the methods that write these bytes, or the packet, Minecraft writes them at once. *What is assumed.* Mods write blocks through the three methods. Those known to do otherwise turn all of
this off (`Choice`). Nobody writes into the bytes of a finished packet or a tag that is about to be saved.

**What checks this.** `SharedContainerTest` lets copies of copies write at random and compares each with a list that has its own numbers, also with threads that copy while others write. Two of them join after one has read what the other wrote, and then go on separately. `ChunkParcelTest` compares the bytes
of random chunks with Minecraft's and changes the chunks in between. `SharedLightTest` does the same with light, with somebody in between who writes past all methods. In the game, `-Dduel.sides=true` compares all blocks, biomes and light of client and server and counts
how much of it is there only once.
