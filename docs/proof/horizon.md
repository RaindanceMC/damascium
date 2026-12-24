# Beyond the render distance: the same world with fewer faces

Code in the package `horizon`. What the player has seen, or what is stored in the world, stays visible after its chunks are gone. No other mod is needed for that. The faces end up in `FarTerrain`, so `docs/proof/far.md` says which of them are drawn.

The aim is the picture of a larger render distance. It is not reached bit by bit like nearby. This page says how far off it can be.

## 1. What is kept of a chunk

A *cell* of level `L` is a cube of `2^L` blocks along each axis, and a *tile* has 64 x 64 columns of cells. Level 0 is made from blocks, every other one from the four tiles below it.

Each block is one of these (`Substances`):

- *solid*, if its shape fills at least two fifths of the block and its texture covers at least half of that,
- *clear*, if it is drawn blended: water, ice, stained glass,
- *a cover*, if it is flat and lies on the block below: snow, carpets. That block takes its look,
- *nothing*: air, grass, fences, torches.

Some of what is nothing still stands there for everybody to see, or stands in water: grass, flowers, kelp, vines. These *plants* are kept in a list of their own, so that nothing said about gaps has to change. Section 5 says what becomes of them.

A column is a list of *runs* of cells with the same look. Between two runs that do not touch there is a *gap*, which knows how light it is.

*Buried blocks.* A solid block is *buried* if the six around it are solid, too. Those in the next chunks are unknown here, so nothing at the border of a chunk is buried. Which block it is does not matter, so all of them count as the same (`Run.BURIED`), and a column has a fourth of the runs.

**Lemma 1.** *At no level a buried cell can be seen.* Let a side of a solid cell be drawn, because the next cell is not solid or because the tile ends there. The cell has a solid block. Go from that one straight towards the side: the last solid block on the way has something next to it that is not solid, or lies at the border of its chunk. So it is not buried.
`TileMerger` never takes the look of a buried cell if it can have another one, so the whole cell does not count as buried either. ∎

*Caves.* A gap is *dark* if no block in it gets any light from the sky. That is what it keeps: the number for the sky is 0 below a dark one, and at least 1 below all others. Light from the sky loses one step per block, except straight down. So the way from any block of a dark gap to one under the open sky leads through at least 15 blocks.

A cave like that is only seen by who looks through its mouth. The same holds for the space below a wide platform, but there is no wall around that, so everybody sees it from the side. Whoever fills up everything dark makes blocks hang below such structures that are not there. Therefore `Caves` only fills up a dark gap if

- it ends below the sea, where the ground is all around it, and
- at least 8 blocks without any gap lie on it, more than a floor or a platform has.

A lake at its bottom goes with it.

Nothing gets lost by that: gaps are stored as they are, and only filled up when somebody looks for the faces. Worlds without a sky keep all gaps, flat ones too.

## 2. Coarser levels hide nothing and add at most one cell

**Lemma 2.** *A cell of level `L` is solid if and only if one of its `8^L` blocks is.*

`TileMerger` makes a cell solid if one of the eight below it is. The rest follows by induction. ∎

*Water.* Its surface is what everybody looks at, and it is as flat as nothing else. If it rose to the end of its cell, there would be a step wherever two levels meet, and through its side one would see the ground without any water in front of it. So a clear run also keeps how far its surface lies below the end of its last cell (`Run.drop`).
Up to level 3 that is exact.

A gap of the coarser level lies inside of one gap in each of the four columns. It is dark if all four are.

So the solid blocks lie inside the solid cells. The other way round, every point of a solid cell is at most `sqrt(3) 2^L` away from a solid block. A point at the distance `d` moves by at most `sqrt(3) 2^L p / d` pixels, with `p` the number of pixels that one block covers at the distance of one block
(`height / (2 tan(fov / 2))`, 771 for 1080 lines and 70 degrees).

**Theorem 1.** *If tiles of level `L > 0` are only used beyond `sqrt(3) 2^L p / E` blocks, every edge of the picture is at most `E` pixels from where the blocks would put it, and no solid block is missing.* ∎

That is the rule of `TileTree`. `E` is the setting for the quality. The levels do not add up: the error counts from the blocks, not from the level below.

## 3. Every place is drawn once

`TileTree` starts with the coarsest tiles in reach. It takes the four finer ones instead of a tile if that is too coarse where it comes closest, and if all four are there. So the tiles that are drawn are the leaves of a tree: no two overlap, and together they are what the coarsest ones cover.

A tile that is not built yet leaves its place to the coarser one, as long as that is there. So nothing disappears while something finer is on its way.

*The border to the blocks.* A section of the world is *near* if the engine has built it (`Landscape.ready`). `farpack.glsl` looks up the section of the blocks behind each face, and leaves the face out if that one is near. All four corners ask about the same section, and no face goes from one section into the next where one of them may be near (`TileMesher.mesh`, `staysInSections`).
Cells are never larger than a section there (`Horizon.cellDistance`). So each section is drawn by exactly one of both, and it changes from one to the other between two pictures. ∎

Chunks would be too coarse for that. The engine never builds what nobody can see, like the ground deep below the last chunks, so some of them are never complete. Their water would be drawn twice.

## 4. No cracks

Inside of a tile a side is drawn wherever a solid cell has a neighbour that is not. So the solid part of a tile is closed.

At the edge of a tile the neighbour may have another level, or be blocks. There the sides are drawn as if nothing was behind the edge, down to where the ground begins to be out of sight: the lowest top of the columns along this edge in both levels that may meet here, and one cell of the coarser one below it.
Take a ray that comes from outside, passes the edge and meets no side. Then it passes through a gap or above everything in the first tile, and goes on in the next one, whose sides are closed at the same edge. Below the lowest top of both there is no gap to come from. The other level may fill up less caves, because its cells begin and end elsewhere. That moves the end of a gap and the thickness of what lies on it by less than two cells each, so for this question a cave only counts as filled up if it would be with two cells to spare. ∎

## 5. Colors

From `128` blocks on, one block is at most 6 pixels wide, and Minecraft draws its texture from the smaller copies. Beyond `p` blocks that is a single color: the mean of the texture, with the light of each texel added up instead of the numbers. `Substances` takes that mean, multiplies it with the tint of the biome, blended like nearby,
and with how bright Minecraft makes this side. So beyond `p` blocks a face has the color that the blocks would have, apart from what darkens their corners.

*Corners.* Minecraft lights each corner of a top with the mean of four blocks above it: the one over the top itself, two at its sides and one across. Whatever is solid there counts a fifth. A block at a side touches two corners and one across only one. So with `s` solid ones at the sides and `c` across, the mean over the top is `1 - 0.8 (2 s + c) / 16`. `ChunkScan` keeps `2 s + c` in eight steps, and `TileMerger` takes the mean of the tops that become one. It rounds up in some columns and down in others, so that the error does not grow with the levels.

*Upright sides.* Here the four blocks of a corner lie in the layer in front of the side: the one before it, one above or below that, one at the left or right, and one across. So over all corners of the side of `h` blocks let `n` be how often any of the last three is solid, then the mean is `1 - 0.05 n / h`. `TileMesher` counts that from the three columns in front. A wide floor makes `n = 4`, which takes a fifth from the lowest block, and a wall at one side of a high one takes a fifth from all of it.
A cell of a coarser level only has one row of blocks at each of its ends that touches others, so there the loss counts for `1 / 2^L`. On the other hand it may as well stand for `h` steps of one block, where each side loses a fifth and each top does, too. So such a side takes the darker one of its own number and that of its top. On a slope with a step at every block that is exact, on flatter ones the sides of coarse levels stay up to a fifth too light.

Closer than that the texture itself has a pattern. A face also names the texture that lies on whole blocks there (`FarTextures`). `distant.fsh` looks it up in the same copies as the terrain nearby and multiplies the color with *texel / mean*. In the smallest copy both are the same, so nothing changes far away, and nearby the pattern is that of the blocks.
What is missing are the parts that lie over the first texture, like the grass that hangs over the side of its block: they only count for the mean. Shader packs get the color alone, since there is no texture in what they know about far terrain.

*Light.* Minecraft looks up the light of a block between two entries of its table, not in the middle of one: `15` lies halfway between the last two. `distant.vsh` looks at the same place, otherwise all far land would be 6 % brighter by day.

*Sky.* Minecraft mixes the color of the fog, and with it that of the sky near the ground, for the render distance: the farther, the bluer. It does so for up to 32 chunks, so without a shader pack that is what it gets told (`Horizon.reachOfSky`). The fog of the terrain ends where far terrain does.

*Plants.* A texture with holes that stands upright, is about as large as a side of the block and is not lit by where it looks (`Substances.Plant`) becomes one or two sheets through the middle of its block, one along `x` if it looks along `z` at all, and one along `z` likewise. Two that cross each other along both diagonals so become two along the axes. That way, sheets of blocks next to each other are one face.
The pixels use the texture itself instead of its smaller copies, as Minecraft does for these. So each blade has the edges it would have nearby. Its light may be off by two of the 15 steps, except that the brightest and the darkest are exact. Otherwise kelp would be another run at each depth.
Only level 0 has plants. A tile of level 1 is at least `sqrt(3) 2 p / E` blocks away, 890 with the default of 3 pixels. There a blade is a twentieth of a pixel wide, and what is missing is the mean of grass and ground.
Those without any light from the sky are left out as well, if they do not stand in water: they are in caves.

## 6. Two depths in one picture

Without a shader pack, the depth of Minecraft ends at four times the render distance, and near its end it cannot tell faces apart that are blocks away from each other. So far terrain gets a depth `f` of its own (`FarPainter`). Let `A z + B` and `-z` be the last two rows of Minecraft's projection for a point at `z`, and `A' z + B'` the third row of the new one. Then

`A' z + B' = (B' / B) (A z + B) + (B' A / B - A') (-z)`,

so the new third row is a mix of the two old ones, however the camera was moved or shaken before. The way back is the same line, solved for the old depth.

**Theorem 2.** *A pixel shows far terrain if and only if Minecraft's terrain does not cover it and far terrain does, and everything that is drawn later hides behind far terrain as it would behind blocks at the same place.*

`seam.fsh` first writes the nearest depth wherever Minecraft has drawn something, and the farthest elsewhere. Nothing passes the test against the nearest one, so nothing of far terrain is drawn there. Afterwards it writes the depth of far terrain into the other one, converted by the line above. What would be beyond the end of that gets the last number before the end, which is still in front of the sky. ∎

This needs no order between both, because faces of far terrain only stand in sections that Minecraft's terrain does not fill (section 3). A hill far away can never be in front of a near one, except for faces at the border itself, where both are the same blocks.

*Shader packs* get far terrain the way Distant Horizons hands it over, with the depth of its own that they expect, so whatever a pack does with that works here too (`DistantTerrain`). Two things are different then.

- Many packs shake the picture by a part of a pixel each frame. A face may miss a pixel at the border that the blocks do not have either. So the sections at the border are drawn by both, nearby on top.
- If the pack does not know far terrain, or the player does not want it shaded, it is drawn after everything of the pack, as without one. It then looks like Minecraft next to blocks that look like the pack, so there is a border to see. The pack gets told that the world ends at the render distance, and lets it fade out there.

## 7. Where chunks come from

- *The player.* A chunk is looked at two seconds after it has come, when its light is there, again after blocks have changed in it, and a last time before it leaves (`Horizon`).
- *The world on the disk* (`WorldImport`). In a world of one's own, every chunk that Minecraft has ever stored is read once, those near the player first. Nothing is written into the world, tiles lie next to it in `damascium/`.
- *The server* (`HorizonServer`). With Damascium on it, it does the same for its worlds as soon as somebody asks, and looks at each chunk again when it is saved. So it knows more than any of its players.
- *Nobody yet* (`Explorer`). If the player wants that, the world makes the chunks that are missing. These are real ones, stored like all others, because half of a chunk that is thrown away can never be told from a damaged one. Therefore the world grows, by about 8 KB for each chunk. It rests whenever the server needs more than 35 ms for a tick.

*What goes over the network.* Numbers of blocks differ between games with other mods, so a tile names them (`NamedTile`). The player asks for tiles by place, together with the version they have, and the server only sends those that are different. A version is a sum over the content, so two different ones agree by accident once in 4 billion times, until the tile changes again.

A server has no textures, so `BlockShapes` decides from the shapes alone what is solid, clear or a cover. If the player's `Substances` would call a block nothing that the server calls solid, it is drawn with the color of its texture.
