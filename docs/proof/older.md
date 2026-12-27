# What the versions before 26.4 do in another way

`fabric-26` draws the same terrain in every version it is built for, but what Minecraft would have drawn is not the same everywhere. Each rule names the code that follows it and the test that asks the
Minecraft of that version. The lemmas of [PROOF.md](../PROOF.md) hold in all of them, as none depends on what is said here but lemma 22.

**O1 (whole numbers).** *Until 26.3 a corner gets the colour that Minecraft's mesher would have written.* There the mesher makes a tint `t` darker by a brightness `b`, both bytes, and stores `floor(t b / 255)`
as the colour of the corner (`ARGB.multiply`), which the shader reads as `c / 255`. From 26.4 on it stores both, and the shader multiplies the fractions. `Quads` always stores both. With `WHOLE_NUMBERS` our shader computes
`uvec3(t * b / 255u) / 255.0`: the product is at most 65,025 and exact, a division of whole numbers that are not negative rounds down in GLSL as in Java, and what is left is the conversion Minecraft's attribute goes through.
So the values are equal, not only close. ∎ (`MesherTest`, `TerrainTest`)

**O2 (biomes of cells).** *Until 26.3 a block takes its biome from the same cell of 4x4x4 blocks as in Minecraft.* `BiomeManager` moves the eight cells around a block by numbers that only depend on the seed and the cell, and takes the nearest one,
the first of equals. `BiomeZoom` moves each cell once and sums the same three squares in the same order, so each distance is the same number, and it goes through the eight in the same order. `SectionBiomes` reads the cells
from the chunks it already holds: a column of the grid that lies in a chunk is what `getNoiseBiome` finds there, with the height clamped as there, and without a chunk it asks the level. If all eight have one biome, no distance is needed. ∎
(`BiomeZoomTest`, `MesherTest`)

**O3 (sections that appear).** *Until 26.2 all corners of a new section are equally far from being there, and a section close to the camera is there at once.* Before 26.3 Minecraft hands the shader one number per section, `min(1, (now - since) / fade)`,
and since then the shader mixes it with the distance of each corner. `AS_ONE` leaves the mix out. Until 26.2 a section also starts without fading if its centre was less than `sqrt(768)` blocks from the camera when
it was built, which `Version.appearsAtOnce` asks at the same moment, when `Engine` sets `since`. ∎ (`TerrainTest`; that moment itself is not tested)

**O4 (depth that runs forwards).** *In 26.1 lemma 22 is not needed.* OpenGL draws near things at depth 0 there and far ones at 1, from `-1` to `1` before the viewport, cleared to 1 and tested with `<=`, exactly as on 1.21.1. With `ClipDepthOf = (x, y)` a corner gets
`z = x w + y`, so the depth in the buffer is `(z / w + 1) / 2 = (x / 2 + 1 / 2) + (y / 2) / w`. That pair is `DepthOf` in the kernels, and with it lemma 1 holds as it stands there: `y < 0` makes depth grow with the distance, `shrink.glsl` keeps the largest of four,
and `NEAREST` is 0. ∎ (`EngineTest`)

**O5 (sorting before 26.2).** *Lemma 26 holds in 26.1.* There a mesh writes its sorted indices into a buffer of its own (`SortState.buildSortedIndexBuffer`) instead of one for all. The keys and the sort are the same, six indices per quad follow in the same order, and `SortStateMixin`
reserves and closes the same number of bytes. Threads that build sections sort by other distances and never get there. ∎ (`BackToFrontTest`)

**O6 (light and colour before 26.1).** *In 1.21.11 a corner gets the light and the colour that Minecraft's mesher would have written.* There the colour is one number per channel, `as8BitChannel(shade * side * tint)`, multiplied in floats
from left to right, and nothing is left for the shader to make darker. `QuadShading` multiplies the same floats in the same order.
A quad without a tint is grey at every corner. There `255` is the colour and the number itself the brightness, so O1 gives back `floor(255 b / 255) = b`. For the others it looks for one colour `t` and four brightnesses `n` with `floor(t
n / 255) = c` at every corner and in every channel, because a quad with one colour takes 16 bytes and one with four needs a shape of its own (lemma 46). It tries `n` in proportion to how bright the corners are, and takes the smallest
`t` with `t n >= 255 c` for all of them, then checks all twelve numbers. If nothing fits, the quad keeps its four colours with 255 as brightness, and `floor(255 c / 255) = c`. ∎ (`QuadShadingTest`)
Corners between those of a side are weighted sums, and a sum of floats depends on its order, which is why `smooth` adds in Minecraft's. The light of a corner is the mean of four whole numbers, where a block without light counts
as the one in front of the side. ∎ (`MesherTest`)

**O7 (four layers).** *In 1.21.11 every quad is drawn in the pass Minecraft draws it in.* The block chooses the layer there, so `BlockModels.layer` answers for all of its quads and `Layer.OWN` never comes back. Strings of traps blend as well, but later, in a pass
of their own. They are counted and drawn like translucent quads, `BLENDS` is 2 instead of 1, and the draws of both stand in one buffer, one row per layer. ∎ (`MesherTest`, `TerrainTest`)
One thing is different, as on 1.21.1: we draw the strings of far sections first, Minecraft those of near ones. Where two strings of different sections cover the same pixel, both shine through here, and there the near one hides the other.

**O8 (the back of water in 26.1).** *Lemma 16 holds in 26.1.2 with `B_j = A_(3-j)` for water.* There Minecraft writes the back of a liquid's side from the last corner to the first, in all other versions it starts with the first corner again and then goes
the other way. Both go around the same corners, only the start differs, and with it which diagonal cuts the quad. `Version.BACK` is where it starts: `QuadPairs.join` takes two quads for a pair only if all four corners fit that order, and the shader turns
the stored one in the same order, so the triangles are Minecraft's own. The rest of the proof does not ask where a side begins. ∎ (`QuadPairsTest`, `MesherTest`)
