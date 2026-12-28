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

A cave like that is only seen by who looks through its mouth. The same holds for the space below a wide platform, but there is no wall around that, so everybody sees it from the side. Whoever fills up everything dark makes blocks hang below such structures that are not there. Therefore a dark gap is only filled up with the rock above it if

- it ends below the sea, where the ground is all around it, and
- at least 8 blocks without any gap lie on it, more than a floor or a platform has.

A lake at its bottom goes with it.

*Caves full of water.* Light loses a step in each block of water as well, there even straight down. So the same 15 blocks lie between the open sky and a cave that is full of water, if none of its blocks gets any light. `ChunkScan` knows the light of every block and fills up such a cave by the same two rules, whatever there is between its floor and its roof. Only at the bottom of a deep sea it is dark outside of a cave, too. Who looks below an overhang of 8 blocks down there, through 15 blocks of water, sees rock where there would be more water.

`ChunkScan` does all this before it asks what is buried, because the walls of a cave that nobody sees are what takes most of the room: every kind of rock and ore in them would be a run of its own. A world of 22,000 chunks takes 54 MB instead of 92, and to look through all of it takes 48 seconds of CPU time instead of 88. Of the faces of a tile at level 0 only 8,900 of 15,000 are left, the others were in caves full of water. `Caves` stays for the coarser levels, whose gaps begin and end elsewhere. Worlds without a sky keep all gaps, flat ones too.

**Lemma 11.** *For caves without water, no face changes if the scan fills them up instead of the mesher.* Both fill up the same gaps with the same look: the roof counts from the last gap that stays, its lowest block gives the look, and dark is what every block of the gap is. Then a buried cell has solid ones on all six sides, so no face of it is drawn (Lemma 1). The others keep their looks. ∎ `TileMesherTest.cavesOnlyChangeWhatIsStored` compares every side of every block.

## 2. Coarser levels hide nothing and add at most one cell

**Lemma 2.** *A cell of level `L` is solid if and only if one of its `8^L` blocks is.*

`TileMerger` makes a cell solid if one of the eight below it is. The rest follows by induction. ∎

*Water.* Its surface is what everybody looks at, and it is as flat as nothing else. If it rose to the end of its cell, there would be a step wherever two levels meet, and through its side one would see the ground without any water in front of it. So a clear run also keeps how far its surface lies below the end of its last cell (`Run.drop`).
Up to level 3 that is exact.

A gap of the coarser level lies inside of one gap in each of the four columns. It is dark if all four are.

So the solid blocks lie inside the solid cells. The other way round, every point of a solid cell is at most `sqrt(3) 2^L` away from a solid block. A point at the distance `d` moves by at most `sqrt(3) 2^L p / d` pixels, with `p` the number of pixels that one block covers at the distance of one block
(`height / (2 tan(fov / 2))`, 771 for 1080 lines and 70 degrees).

**Theorem 1.** *If tiles of level `L > 0` are only used beyond `sqrt(3) 2^L p / E` blocks, every edge of the picture is at most `E` pixels from where the blocks would put it, and no solid block is missing.* ∎

That is the rule of `TileTree`. `E` is the setting for the quality. If less than 256 MB of the graphics card are free, `Frugality` takes 1.5 times as much, up to four times in a row, and everything here holds with that `E`. The levels do not add up: the error counts from the blocks, not from the level below.

*Why `E` is 3.* A pixel shows the mean of all that is behind it, but the graphics card only asks at its middle. Blocks smaller than a pixel turn into noise that way, so finer is not always better. Twelve pictures of four places, compared with the same ones with 16 samples per pixel and nothing but single blocks (root of the mean square, where the
far land differs at all, 1080 lines):

| `E` | 1 | 2 | 3 | 4 | 5 | 6 | 8 |
|---|---|---|---|---|---|---|---|
| hills | 8.93 | 8.50 | **8.49** | 9.09 | 9.57 | 11.33 | 12.88 |
| sea | 10.30 | 9.94 | **9.51** | 10.21 | 12.16 | 12.47 | 14.68 |
| forest | 15.55 | **15.10** | 15.29 | 15.73 | 17.69 | 20.53 | 24.51 |
| from above | 6.01 | 5.94 | **5.60** | 6.09 | 6.74 | 7.48 | 8.32 |

## 3. Every place is drawn once

`TileTree` starts with the coarsest tiles in reach. It takes the four finer ones instead of a tile if that is too coarse where it comes closest, and if all four are there. So the tiles that are drawn are the leaves of a tree: no two overlap, and together they are what the coarsest ones cover.

A tile that is not built yet leaves its place to the coarser one, as long as that is there. So nothing disappears while something finer is on its way.

After joining there is no coarser one either, and with 128 chunks 1,300 tiles are missing. Those nearby come first, so the horizon would stay empty the longest. Therefore tiles that are two levels coarser than they should be come before all others if more than 64 are missing (`TileTree.standIns`). One of them stands in for up to 16, so all of them together cost a sixteenth.

*Part by part.* A stand-in has sixteen parts, each as large as one of those tiles (`Parts`). It leaves out a part as soon as nothing is missing there any more. Before, it stayed until the last of the sixteen was there, and what was finished long ago, or the blocks themselves, lay below cells of 16 blocks for some seconds.

**Theorem 6.** *Every place in reach that a tile knows something about is drawn by exactly one tile, or by none if neither its own nor anything coarser is there.*

`visit` returns the parts of a tile in which nothing is missing. For a tile that is drawn, unknown or replaced by blocks that is all of them. For any other it is put together from its four children, and a part counts only if all of the child that lies in it does. By induction from the finest level, what is drawn below a tile never overlaps, and it covers at least the parts returned.
A stand-in keeps of what is drawn below it only what lies in those parts, and draws only faces in the others. Each tile below fills whole parts or lies in one, since it is at least one level finer. So both together cover every part, and none twice. No face of the stand-in lies in two parts, because its faces end at every sixteenth cell (`TileMesher.mesh`, `longest`), and `farIsFiner` asks for the block behind a face, which only that part has. Its sides are closed there, as at any border where something else may begin (section 4). ∎

A tile that was built for a place far away has longer faces. If it has to stand in all the same, after a jump, it is drawn as a whole until it is built once more (`Horizon.isInParts`).

Nothing stands in for a tile whose blocks are drawn themselves (`SHOWN`). Shader packs that know distant land end the blocks at the render distance `r` in every direction. From the height `h` above the sea that is a circle of `sqrt(r^2 - h^2)` on the ground, so only what lies three chunks and more within that counts as drawn (`Horizon.shownBlocks`). And whoever climbs needs the tiles below that were left out before, so they are fetched 32 blocks earlier (`CLIMB_BLOCKS`).

*The border to the blocks.* A section of the world is *near* if the engine has built it and its column is within the view distance of the search that the picture is made of (`Landscape.ready`). Both matter: the engine keeps a square of sections but only draws a circle, so what a player has walked away from may still be built. Of the near ones it leaves out only those that no line of sight reaches, and nothing far can be seen there either. `farpack.glsl` looks up the section of the blocks behind each face, and leaves the face out if that one is near. All four corners ask about the same section, and no face goes from one section into the next where one of them may be near (`TileMesher.mesh`, `staysInSections`).
Cells are never larger than a section there (`Horizon.cellDistance`). So each section is drawn by exactly one of both, and it changes from one to the other between two pictures. ∎

Tiles that lie three chunks and more within the render distance are left out altogether, as nothing of them would be drawn. But that only holds once their chunks are there: after joining, after a jump, or with a slow server they are not. So `Surroundings` looks for all chunks in that circle whenever
the player gets to another one, and the tiles are drawn like all others until none was missing for a second, which is enough to build them.

Chunks would be too coarse for that. The engine never builds what nobody can see, like the ground deep below the last chunks, so some of them are never complete. Their water would be drawn twice.

## 4. No cracks

Inside of a tile a side is drawn wherever a solid cell has a neighbour that is not. So the solid part of a tile is closed. What the neighbour looks like does not matter for that, only whether it is solid. So all solid runs of a column that touch each other count as one there (`Columns.shape`), and of ten runs about two are left.

At the edge of a tile the neighbour may have another level, or be blocks. There the sides are drawn as if nothing was behind the edge, down to where the ground begins to be out of sight: the lowest top of the columns along this edge in both levels that may meet here, and one cell of the coarser one below it.
Take a ray that comes from outside, passes the edge and meets no side. Then it passes through a gap or above everything in the first tile, and goes on in the next one, whose sides are closed at the same edge. Below the lowest top of both there is no gap to come from. The other level may fill up less caves, because its cells begin and end elsewhere. That moves the end of a gap and the thickness of what lies on it by less than two cells each, so for this question a cave only counts as filled up if it would be with two cells to spare. ∎

Blocks may also begin in the middle of a tile, at the border of any chunk (section 3). Cells of one block end where the blocks do, so nothing changes for them. Larger ones do not, and where such a cell is higher than the blocks before it, the way below its top was open. So in tiles that stay in their sections, the borders of chunks between larger cells count as edges, each with the lowest top along its 16 blocks (`TileMesher.borderFloor`).

What is drawn only for that is seen through a gap that is a cell or two high, if at all. The proof needs it to be there, not to look like anything in particular. So solid cells on top of each other become one side there, with the look of the uppermost (`TileMesher.closeCracks`), and a meadow ends in grass instead of a thin line of dirt. In the finest tiles that is every eighth face.

The same goes for the parts of a stand-in. It may meet tiles there that are two levels finer. Their ground can be lower than two of its cells, and then there is a gap below its side until that part is replaced.

*Faces of different sizes.* Beside one large face may lie many small ones, whose corners are somewhere on its edge. The graphics card rounds every corner to `1/256` of a pixel in both directions. So the edge of the large face is off by at most `sqrt(2) / 512` pixels,
and so is each corner that should lie on it. Between them is a gap of up to `sqrt(2) / 256 = 1/181` pixels, and with what the numbers themselves lose less than `1/128`. If the middle of a pixel lies in there, it shows what is behind the ground, or the bottom of the sea.
Therefore each face reaches a bit over its edges. Let `p` be a corner seen from the eye, `d` how far away it is, `n` the part of `p` that is upright to the face and `b` the part along the direction in which the corner moves by `t`. The edge that it takes along, together with the eye,
spans a plane. The corner leaves that plane by `t |n| / sqrt(b^2 + n^2)`, which looks from the eye like the angle `t |n| / (d sqrt(b^2 + n^2))`. So with

    t = s d sqrt(b^2 + n^2) / |n|

every edge moves outwards by the angle `s`, wherever one looks from. `s` is `1/64` of a pixel in the middle of the picture, and more than that elsewhere.

**Lemma 3.** *Between two solid faces that meet no pixel shows what is behind both, unless one of them is seen from less than `d / 1500` above its plane.*

The face covers what lies up to `1/64` of a pixel beside its edge, and the gap is less than `1/128` wide. `t` never gets larger than `d / 64`, or the corners of a face that is seen edge-on would end up anywhere. That leaves half of `s` as long as `|n| / d >= 32 s`, with `s = 1/64` of `1/771` ∎

Terrain nearby stays in front of what reaches over the border, because it is drawn first.

*What the test has to know.* Only edges move by no more than `s`. A corner moves along with both of its edges, and where a face is seen from a small angle these are nearly the same line in the picture. Then the corner ends up several pixels further along that line. So `fartest.glsl` grows the box of a face by `t` itself (`farReach`).
Along one axis, `t = s d sqrt((b / n)^2 + 1)` gets larger with `d` and `b` and smaller with `n`. For a box around many faces the largest `d` and `b` in it and the smallest `n` of the planes in it give a `t` that is large enough for every corner. Nothing moves along `n`, so a face never leaves its plane, and which side of it is seen stays the same.

*Clear faces* blend with what is behind them, and would do so twice where they reach over each other. Even without that the rounded edges lie over each other as often as they leave a gap. So the graphics card does not decide alone which pixels a clear face has (`distant.fsh`). For the middle of a pixel, `on` is the point of the plane that is seen there. The face keeps the pixel if and only if `low <= on < high` along both axes.

**Lemma 4.** *Of all clear faces in one plane, each pixel is drawn by exactly the one that `on` lies in.*

`on` comes from the pixel, the plane and the camera, and all faces of a plane calculate it with the same numbers in the same order. An edge that two faces share is one whole number of blocks minus the place of the camera, for both. So whatever is rounded is rounded alike, and `on < edge` is true for one side exactly when `on >= edge` is false for the other. No pixel is kept twice.
It is not lost either: since faces reach over their edges by `1/64` of a pixel, the card offers it to the face it belongs to. `on` itself is off by less than a thousandth of a pixel. ∎

At the border the water nearby is drawn as Minecraft does it, with rounded edges. Where the chunk across a corner is not loaded, that corner of the water even lies some hundredths of a block lower, because Minecraft takes the mean with what it believes to be air there. Its gaps are closed after it: the clear faces next to it are drawn once more, a bit farther away and with all pixels they cover, up to `1/8` over the border (`FarPainter.drawBorder`). The depth of what is there already rejects everything but the gaps.

## 5. Colors

From `128` blocks on, one block is at most 6 pixels wide, and Minecraft draws its texture from the smaller copies. Beyond `p` blocks that is a single color: the mean of the texture, with the light of each texel added up instead of the numbers. `Substances` takes that mean, multiplies it with the tint of the biome, blended like nearby,
and with how bright Minecraft makes this side. So beyond `p` blocks a face has the color that the blocks would have, apart from what darkens their corners.

*Corners.* Minecraft lights each corner of a side of a block with the mean of four blocks in the layer in front: the one before the side itself, one beside it, one above it, and one across. Whatever is solid there takes a fifth. The one across also counts if both others are solid, whatever it is. In between it is linear along both axes.

On level 0 that is what far terrain does, too. A face names in 8 bits (`Edges`) along which of its four edges the blocks in front are solid, and across which of its corners. `TileMesher` only joins sides if both have the same along the edges they share, and none along the one between them. Let `a` and `b` be 1 at one edge of the face each and fall to 0 within one block. One edge takes `2/5 a`: a fifth at both corners of a block for the one beside, and another one for those across, since a row of solid blocks goes on.
Where two edges meet, both have counted the block across. So with the bits `l` and `m` of the edges and `c` of the corner the share that is missing is

    2/5 (sum over the edges: l a) + 1/5 (sum over the corners: (c - l - m) a b),        c = 1 if l = m = 1.

**Lemma 5.** *At every corner of every block of a face that is the number of Minecraft.* Inside the face `a = b = 0`, and nothing in front is solid. At an edge but at none of its corners `a = 1`, `b = 0`: two blocks are solid, the one beside and the one across, `2/5`. At a corner `a = b = 1`: `(2 l + 2 m + c - l - m) / 5 = (l + m + c) / 5`. ∎ `TileMesherTest` compares both for each side of random tiles. Between the corners, Minecraft splits each side into two triangles, and here it is the surface through all four.

Each term is a product of something along one axis and something along the other. So `edges.glsl` does not ask for the middle of a pixel, but takes the exact mean over the rectangle that the pixel covers. Far away that is the mean over the face, and nothing flickers on the way. Shader packs color the pixels themselves, and only ask for the color of the corners. They get it with the mean of the face, and `CornerColors` finds the name under which the pack hands it on to its pixels. Whatever it does with that name there, `Translator` puts the color times `(1 - dark) / (1 - mean)` in its place. A pack that hides the color in something else, or has a geometry shader, keeps the mean.

*Coarser levels* have one number for a whole side. With `s` solid blocks beside a top and `c` across, a corner more or less, the mean over it is `1 - 0.8 (2 s + c) / 16`. `ChunkScan` keeps `2 s + c` in eight steps, and `TileMerger` takes the mean of the tops that become one. It rounds up in some columns and down in others, so that the error does not grow with the levels.

For the upright sides of coarser levels let `n` be how often, over all corners of a side of `h` blocks, any of the three blocks is solid. Then the mean is `1 - 0.05 n / h`. `TileMesher` counts that from the three columns in front. A wide floor makes `n = 4`, which takes a fifth from the lowest block, and a wall at one side of a high one takes a fifth from all of it.
A cell of a coarser level only has one row of blocks at each of its ends that touches others, so there the loss counts for `1 / 2^L`. On the other hand it may as well stand for `h` steps of one block, where each side loses a fifth and each top does, too. So such a side takes the darker one of its own number and that of its top. On a slope with a step at every block that is exact, on flatter ones the sides of coarse levels stay up to a fifth too light.

Closer than that the texture itself has a pattern. A face also names the texture that lies on whole blocks there (`FarTextures`). `distant.fsh` looks it up in the same copies as the terrain nearby and multiplies the color with *texel / mean*. In the smallest copy both are the same, so nothing changes far away, and nearby the pattern is that of the blocks.
What is missing are the parts that lie over the first texture, like the grass that hangs over the side of its block: they only count for the mean. With a shader pack the pattern goes the same way as the corners below: `Translator` puts the color times *texel / mean* wherever the pack reads the color of its pixel.

*Light.* Minecraft looks up the light of a block between two entries of its table, not in the middle of one: `15` lies halfway between the last two. `distant.vsh` looks at the same place, otherwise all far land would be 6 % brighter by day.

A gap has one number for all of its light, and water keeps how light it is above it and at its bottom. In between the light of the sky loses one step for each block, unless it comes from the side. So `k` blocks deep it is at least the one above less `k`, and never less than at the bottom, and that is what the sides in there get.

*Sky.* Minecraft mixes the color of the fog, and with it that of the sky near the ground, for the render distance: the farther, the bluer. It does so for up to 32 chunks, so without a shader pack that is what it gets told (`Horizon.reachOfSky`). The fog of the terrain ends where far terrain does. From 1.21.11 on, rain has haze that begins behind the player. Right in front of them it stays as thick as without far terrain, so nobody sees more because of it (`DistanceFog`).

*Plants.* A texture with holes that stands upright, is about as large as a side of the block and is not lit by where it looks (`Substances.Plant`) becomes one or two sheets through the middle of its block, one along `x` if it looks along `z` at all, and one along `z` likewise. Two that cross each other along both diagonals so become two along the axes. That way, sheets of blocks next to each other are one face.
The pixels use the texture itself instead of its smaller copies, as Minecraft does for these. So each blade has the edges it would have nearby. Its light may be off by two of the 15 steps, except that the brightest and the darkest are exact. Otherwise kelp would be another run at each depth.
Only level 0 has plants. A tile of level 1 is at least `sqrt(3) 2 p / E` blocks away, 890 with the default of 3 pixels. There a blade is a twentieth of a pixel wide, and what is missing is the mean of grass and ground.

*Fewer and larger.* Long before level 1 begins, plants get smaller than a pixel, and ten of them share one. Drawing all of them costs the most there and shows the least. So sheets stop shrinking once a block is `W = 2 E / 3` pixels wide, 2 by default. That is `F = p / W` blocks away. At a distance of `d` blocks beyond that, a sheet of `a` by `b` blocks grows by `g = d / F - 1` along both axes, sideways around its middle and
upwards, and only the share `s = a b / ((a + g) (b + g))` of the sheets is drawn. A number that belongs to the place of a sheet decides which ones (`farStays`). Films do the same with leaves and hair (Cook, Halstead, Planck, Ryu: Stochastic Simplification of Aggregate Detail, 2007).

**Lemma 6.** *On average the sheets cover as much as all of them would.* Of the numbers, the share `s` is below `s`, and what is drawn is `(a + g) (b + g)` large: `s (a + g) (b + g) = a b`. ∎ At `d = F` nothing grows and `s = 1`, so there is no edge where it begins. A sheet that has to stay for `d` also stays for everything closer, so on the way there more and more come and none ever goes. No sheet gets more than `W` pixels larger.

The corners and the culling both ask `farStays`. The culling rounds elsewhere, so it lets a thousandth more pass, and what must not stay is hidden by the corners. The box of a sheet grows with it.

Those without any light from the sky are left out as well, if they do not stand in water: they are in caves.

There are more sheets than other faces in view, and few of them can be seen. So they are the second layer of the culling (`far.md`, 3). A sheet has the box of the side it is named after, which goes half a block to the north and west and shows both sides, so `canBeSeen` grows the box by that and never leaves one out for where it looks.
They are drawn after everything solid, and only those that passed in this picture: none has to help hiding others.


## 6. Two depths in one picture

Without a shader pack, the depth of Minecraft ends at four times the render distance, and near its end it cannot tell faces apart that are blocks away from each other. So far terrain gets a depth `f` of its own (`FarPainter`). Let `A z + B` and `-z` be the last two rows of Minecraft's projection for a point at `z`, and `A' z + B'` the third row of the new one. Then

`A' z + B' = (B' / B) (A z + B) + (B' A / B - A') (-z)`,

so the new third row is a mix of the two old ones, however the camera was moved or shaken before. The way back is the same line, solved for the old depth.

**Theorem 2.** *A pixel shows far terrain if and only if Minecraft's terrain does not cover it and far terrain does, and everything that is drawn later hides behind far terrain as it would behind blocks at the same place.*

`seam.fsh` first writes the nearest depth wherever Minecraft has drawn something, and the farthest elsewhere. Nothing passes the test against the nearest one, so nothing of far terrain is drawn there. Afterwards it writes the depth of far terrain into the other one, converted by the line above. What would be beyond the end of that gets the last number before the end, which is still in front of the sky. ∎

This needs no order between both, because faces of far terrain only stand in sections that Minecraft's terrain does not fill (section 3). A hill far away can never be in front of a near one, except for faces at the border itself, where both are the same blocks.

*Shader packs* get far terrain the way Distant Horizons hands it over, with the depth of its own that they expect, so whatever a pack does with that works here too (`DistantTerrain`). Two things are different then.

- Many packs shake the picture by a part of a pixel each frame. A face may miss a pixel at the border that the blocks do not have either. So the sections of the outer half of the render distance are drawn by both, nearby on top.
- Some packs let the chunks fade out in front of far terrain, more so the closer a pixel is to the render distance `b`, upwards and downwards as well. From more than about `0.7 b` above the ground that is everything below the player. So half of the render distance is meant for the height too (`NearSections.within`), and tiles below the player are only left out while the sea is no further away than that (`Horizon.insideBlocks`).
- A pack with programs for far terrain has fog for it. That of Minecraft would end with the chunks and hide everything behind them, so in clear air there is none (`FogRendererMixin`). Distant Horizons does the same. Fog in water, lava and the Nether stays.
- If the player does not want it shaded, it is drawn after everything of the pack, as without one. It then looks like Minecraft next to blocks that look like the pack, so there is a border to see. Packs that do not know far terrain draw it all the same, see section 10.

*The border with a shader pack.* Packs have one program for water nearby and another one for far water, and few make both look the same. Complementary fades one into the other, but only while it adds up several pictures, which its lower profiles do not. Then the chunks end in steps, with Iris and Distant Horizons just as here. `NearEdge` takes care of that without touching any shader of the pack.

Let `b` be the render distance in blocks and `w = b / 8`, but at least 6 and at most 32. Every pixel `p` gets a distance `R(p)` between `b - 3w/2` and `b - w/2`. How far along it is comes from a pattern in which the pixels next to each other differ as much as they can. Before terrain nearby is drawn, `edge.fsh` writes the depth at which the line of sight through `p` leaves the cylinder with the radius `R(p)` around the camera: a wall. Then the terrain is drawn as always, and afterwards the wall is taken away wherever it is still to be seen.

**Theorem 3.** *If far terrain is there in the whole ring, then a pixel shows terrain nearby if and only if what it shows lies closer than `R(p)`, counted along the ground. No pixel shows where the chunks end.*

A line of sight only gets further away from the camera, counted along the ground. So whatever lies before the wall on it lies within `R(p)`, and whatever lies behind it does not. The depth test lets through the first and nothing of the second, for ground and water alike. A chunk that is not drawn is at least `b` away: Minecraft draws all with `max(|x| - 1, 0)² + max(|z| - 1, 0)² < (b / 16)²`, counted in chunks from the player's, and that root times 16 is the gap between both chunks. Since `R(p) < b`, every pixel ends before the chunks do.

The wall is found again by drawing it a second time with the test for the same depth. The same program with the same numbers gives the same depth, so no pixel of the wall is missed. A pixel of terrain is taken for the wall if both have the same depth by chance: about one in a thousand of the ring with 8 chunks, one in a hundred with 32. It then shows the color of the blocks with the depth of far terrain, which is the same place. ∎

*Where the wall stands.* On most lines of sight nothing nearby reaches `R(p)`: they hit the ground before, or go over all of it. There a wall would be in nobody's way, and drawing it over the whole picture took longer than anything else about the border. So `edge.csh` goes over the boxes of all sections that are drawn. A box whose farthest corner is `f` away along the ground does not matter if `f` is less than the smallest `R(p)`, called `r`.
Of any other one, let `n` be the distance of its nearest place, or `r` if that is more, and `y₀` and `y₁` how far its ends lie above the eye. A line of sight that hits something of it beyond `r` has a slope of `y / d` with `y₀ <= y <= y₁` and `n <= d <= f`. That is between `y₀ / n` and `y₁ / n`, with `f` instead of `n` where `y₀` is above the eye or `y₁` below it. The directions that the box takes up are cut into slices, and each of the 128 slices keeps the lowest and the highest slope of all boxes in it.
Below the slope `s / r` there never is a wall if the sea lies `s < 0` above the eye. `edge.vsh` makes a strip around the camera of the slices, and only there the wall is drawn, and taken away again. ∎

The colors of opaque terrain need no wall. They come after its depth and only go where that is the same (lemma 10).

- Ground below water belongs to that water, although it lies further away. If it ended for itself, there would be water nearby above far ground, and packs color water by how deep it is. So there is no wall where the line of sight reaches the sea before it gets to `R(p)`.
- Far terrain is not always there: the player may have come to a new place just now. `SharedRing` keeps a list of the chunks that are drawn and may reach into the ring, and crosses out what the tiles know. While one is left, the ring moves out of the chunks within a quarter of a second, and comes back once all are there.
- Many packs draw far terrain only from the render distance on, because Distant Horizons lets them expect chunks up to there. Solas begins at `b - 16`. With the ring, its water would end at `R(p)` and there would be nothing but the ground of the sea up to where far water sets in. No name and no option tells that, so `RingCheck` looks. The ring stays away at first. As soon as a picture shows enough terrain nearby between `b - 3w/2` and `b - w/2`, the next one draws far terrain there too, although it is hidden, and `ringcheck.csh` counts how many of these pixels have it at the same place. The ring only comes if three out of four do, for land and for water each. Lines of sight steeper than 0.35 do not count, because some packs measure along the line of sight and others along the ground. After that nothing is counted any more until the pack, its options or the render distance change. Without the ring a pack looks as it does with Distant Horizons.
- Tiles that are left out because the chunks are there (section 3) lie three chunks within the render distance, which is `48 >= 3w/2` blocks. Sections that only the blocks draw are at most half the render distance away.
- If the pack adds up several pictures, the pattern is another one each time and the ring becomes smooth.

## 7. Where chunks come from

- *The player.* A chunk is looked at two seconds after it has come, again after blocks have changed in it, and a last time before it leaves (`Horizon`). Never without its light, which comes some ticks after the blocks: `Arrivals` waits for it. If the chunk leaves even before that, the world on this computer is asked for it (`RealChunks`), and in the world of somebody else nothing changes far away. That world has biomes of its own, so they are found by their names (`ChunkBlocks.World`).
- *The world on the disk* (`WorldImport`). In a world of one's own, every chunk that Minecraft has ever stored is read once, those near the player first. Nothing is written into the world, tiles lie next to it in `damascium/`. Several threads read ahead, but a file only counts as read once all that was in it is stored. Minecraft notes the second in which it has written a chunk, and `WorldImport` remembers that. If it is another one the next time, the chunk is read again: somebody has built there without Damascium or with distant land switched off, or has gone back to a backup. What the game has loaded meanwhile is never older than the disk, so `TileKeeper` prefers it.
- *The server* (`HorizonServer`). With Damascium on it, it does the same for its worlds as soon as somebody asks, and looks at each chunk again when it is saved. So it knows more than any of its players. The first question makes it begin, so for a while the answer is that nobody has been there. The player asks again after one second, and each time there is nothing new it takes twice as long, up to a minute (`RemoteTiles`).
- *Nobody yet* (`Explorer`). If the player wants that, the world makes the chunks that are missing. These are real ones, stored like all others, because half of a chunk that is thrown away can never be told from a damaged one. The 16 chunks of a tile are handed over together, or else each tile would be put together 16 times. Therefore the world grows, by about 8 KB for each chunk. It rests whenever the server needs more than 35 ms for a tick, and only asks for a few at a time while the player waits for chunks of their own, since both come from the same threads.
- *A sketch* (`Sketch`). Until any of the others knows a place, a guess is drawn there, see section 9.

*What goes over the network.* Numbers of blocks differ between games with other mods, so a tile names them (`NamedTile`). The player asks for tiles by place, together with the version they have, and the server only sends those that are different. A version is a sum over the content, so two different ones agree by accident once in 4 billion times, until the tile changes again.

A server has no textures, so `BlockShapes` decides from the shapes alone what is solid, clear or a cover. If the player's `Substances` would call a block nothing that the server calls solid, it is drawn with the color of its texture.

## 8. How the player wants it to look

Haze, colors, light, water and waves of far terrain have settings (`FarLook`, `look.glsl`). Two rules hold for all of them.

*At 100 % nothing changes, except for haze.* A color goes through `damascium_graded` untouched if all three numbers are neutral, that is a comparison and no rounding. Clearness and reflections are products with 1. Waves are left out at 0 %, and that is where they start: Minecraft has none nearby, and shader packs make their own far away as well.

*There is no edge where the chunks end.* Let `e` be the render distance in blocks and `d` how far away a place is, measured flat. Then a setting counts for `s = smoothstep(e, e + 128, d)`, so the picture is a mix `(1 - s) before + s after`. At `d = e` that is the picture before, and since `smoothstep` has no slope there, not even the change begins with an edge. Blocks nearby always look as they did. The waves of a shader pack begin at once, because the water nearby has some as well.

*Haze.* The fog of Minecraft covers the last 64 blocks, whatever the distance. With 1024 of them that is a wall in clear air. So without a shader pack there is haze as well, which grows all the way from its start `s` to where far terrain ends, `D`. At first `s = e`, and the player may choose any other. It is the same function as the fog, `smoothstep(s, E, d)`, only with another end: `E = s + 1.2 (D - s) / h`, with `h` the setting. It starts without a slope, covers three eighths half way with 100 %, and what it leaves at the end is covered by the fog of the last 64 blocks as before.
This is the one setting that changes something at first. With 0 % far terrain looks the same as chunks would.
If `s < e`, the chunks have to have the haze as well, or there would be an edge at `e`. That is why it is the same function: `s` and `E` are what everybody who draws anything asks Minecraft for (`FogRendererMixin`), so blocks, mobs, particles and far terrain all get the same share at the same distance. Under water, in lava or with an effect that blinds, the fog has another end, and all this stays out of it.
A shader pack has a haze of its own for near and far together, which 100 % leaves as it is. It mostly depends on a number that the pack calls something with `FOG_DISTANCE`. Wherever the pack multiplies with that or divides by it, `Preprocessor` writes the number times `1 / h`, and if the same calculation takes a number of blocks off the distance first, that is where the haze starts, so the player may choose it. A pack without such a number keeps its haze.

*Clearness.* Of what is behind the water, a share `t = 1 - a` comes through. That becomes `c t`. Above 100 % at most nine tenths come through, unless it was more before, because water that cannot be seen at all is a hole.

*Reflections.* Shader packs put them over the color of the water with `color = mix(color, reflection, part)`. `Reflections` looks for exactly that: the color that is written is the first of the two, and only the second one has something with "reflect" in its name. The part is then multiplied, and never becomes more than 1 if it was not before.

**Theorem 5.** *Waves make far water neither brighter nor darker on average.*

Each of the three sizes of waves is a landscape of random heights `n(x, z)` that repeats after 256 steps in both directions, smooth in between. A place is brightened by `1 + k n'`, with `n'` the slope along the way the waves move. Over a whole period the slope adds up to `n(256) - n(0) = 0` along each line in that direction, for lines along `x` and `z`, and so for every sum of both. Therefore the mean of `1 + k n'` is 1. That stays true when the waves move, since this only shifts the place, and when they fade out far away, since this only makes `k` smaller. `k n'` stays above -1 for every strength that can be set, so nothing is cut off. ∎

A wave that is smaller than two pixels would flicker, so each size fades out before its steps get that small on the screen. What is left far away are the large ones.
The place in the landscape is worked out in 64 bits for the camera and then taken modulo 256, so waves are as smooth ten million blocks away from the middle of the world as they are there.

## 9. What nobody has seen yet

To fill 128 chunks around a player, a world has to make 51,000 of them, which takes five cores twelve minutes. But how high the land will be does not need a chunk. `GuessedLand` asks the generator about single places.

*Height.* Minecraft's `depth` is 0 where the ground would be without any noise, and changes evenly with the height, so two values tell where that is. From there the final density is asked every 8 blocks upwards while there is stone or downwards until there is some, and then three more times for the last block. Minecraft looks at 8 corners for each 128 blocks of a chunk, and mixes them; this asks at the place itself. Together with the one difference that caves near the surface may open the ground, it is off by one block on average, and by more than 8 at one place in a hundred (`GuessedLandTest`). In amplified worlds it is off by 4, because of the overhangs.
*Biome.* That is not a guess. The same function is asked with the same numbers, only without a chunk that remembers them.

One place takes 41 µs, one chunk 65 ms. With a place for each chunk, and one for each column where those are wider than 16 blocks, the same 128 chunks are known after 3 seconds of one core.

*What is drawn.* Between four places the height changes evenly. What the ground is made of is up to the rules of the world itself: `GuessedSurface` asks them at 16 places around the first one of each biome, as if all of these were in that biome, and takes the most frequent answers for the top block, the soil, the rock and the floor of deep water. That also works for the biomes of data packs and other mods, and takes 9 ms for each biome. In two worlds with 5,600 places, 93 of 100 have the very block that Minecraft puts there; the others are in biomes that mix several blocks, as badlands do. `GuessedTrees` reads from the features of a biome which trees it has and how many it asks for in each chunk, and lets four of each kind grow where there is nothing else. So they have the shape that they will have, also those of mods. With `n` of them per chunk, a square of 6 blocks has one with a chance of `1 - exp(-36 n / 256)`, as if each stood in some square without looking at the others. Where a tree stands is a number made of the place alone, so tiles agree about it wherever they meet, and so do coarse and fine ones. Water is as high as the generator says, with the `drop` of section 2, so that it goes on where real water ends.

*Nothing of it stays.*

- Tiles only get it while their faces are found (`TileBuilder`). What is stored and what is sent never contains any, so a chunk that is only guessed still counts as unknown, and `Explorer` makes it.
- Known columns are copied. So a sketch never covers anything that somebody has seen, and is gone as soon as the chunk is there, since then the tile is built anew.
- Without a generator of Minecraft's kind (flat worlds, the End, generators of mods), without a sky, and in worlds of somebody else nothing is guessed. If the functions of a mod fail, a line in the log says so and the land stays empty as before.

*Is that an advantage over others?* Only a world on this computer has a generator to ask, so on a server nobody sees anything that the server has not sent.

## 10. Shader packs that do not know far terrain

Many packs have no programs for far terrain. They get it as if the render distance were that large: it is drawn with their programs for the terrain nearby (`DistantInputs.nearby`), into the same buffers. The fog of Minecraft, the end of its picture and the uniform `far` move behind the last tile. A pack without `dh_terrain` does not see `DISTANT_HORIZONS` either (`ShaderPack.knowsDistant`): its other programs would look for a second depth and count what is in there once more.

*The names of a pack.* `mc_Entity` is the number that the pack gives to the block a face has its texture from (`FarTextures`). If several blocks share a texture, it is the one that is called the same, or else the first one that Minecraft knows. A face may be 64 blocks wide, so there is no place in the atlas that it could have. It gets a plain texture instead and the mean of the real one as its color, and `pattern.glsl` spreads that over its pixels as in section 5. Only water has a texture of one color, its mean, because some packs look at that and some do not. Tangents, middles of blocks and light follow from the side, the corner and the tile.

*The depth.* A pack has one depth for everything, and gets from there to the place of a pixel with the projection of the game. That begins at `n = 0.05`, so close that 32 bits cannot tell apart what lies 5 blocks behind each other 2,000 blocks away. So solid faces have a depth of their own that begins at `m = 4`, as in section 6, and their programs get a projection to match. Both end at the same `f`.

**Lemma 7.** *If a place has the depth `d` there, it is `1 - a (1 - d)` in the game, with `a = n (f - m) / (m (f - n))`.* So far in front of the camera as `r`, a projection from `n` to `f` gives `f (r - n) / (r (f - n))`. The rest up to 1 is `n (f - r) / (r (f - n))`. Divided by the same for `m`, neither `r` nor anything else but `a` is left. ∎

The order stays the same, and sky stays sky.

**Theorem 4.** *Before a pack looks at its depth, that says for each pixel how far away is what the pixel shows. Far water is drawn exactly where nothing nearby hides it, and no pixel has both that and the same water nearby.*

1. Solid far faces go into their own depth `D`, then everything solid nearby into the depth `N` of the pack and over the colors. So a pixel shows something nearby if `N < 1`, else far terrain if `D < 1`, else the sky.
2. `seam.fsh` (`JOIN`) writes a third depth `J`: 0 if `N < 1`, else `D` converted. Where that is neither 0 nor 1 it goes into `N`, which was 1 there. Now `N` is right for all three kinds of pixels.
3. Far water is drawn against `J`, with the projection of the game, because packs compare its depth with the one behind it. Nothing passes the test against 0. What passes is in front of far terrain, and is written into `N` as well.
4. The hand comes between 2 and 3 and is only in `N`. So each pixel of far water leaves itself out if `N` is nearer.
5. Then comes water nearby. The wall of section 6 goes into `N` once more. Where it is taken away again there is not the sky behind it, but `J`.
6. Both kinds of water blend, so where they were in the same place it would be twice as strong. Nothing in the depth tells that: the ground behind water nearby may be far terrain already. But a pixel shows water nearby if and only if the section of it is drawn from its blocks and the wall lets it through, so if it lies closer than `R(p)`, or the line of sight reaches the sea before that and there is no wall. Faces of far water know the first (section 3), and their pixels work out the same `R(p)` as the wall (`ring.glsl`) and leave themselves out. While there is no ring, all of the face is left out. ∎

*The corners.* Many packs work something out at the corners of a face and let the graphics card blend it in between. One of these things is the place in the map of shadows, which most packs bend so that there is more room for what is near. The blocks nearby are small enough for that, but a far face may be 16 blocks long.

**Lemma 8.** *If the second derivative of `v` along a line of length `L` is at most `K`, blending between the ends is off by at most `K L^2 / 8`.* That is the error of linear interpolation. So a face of 16 blocks is off by up to 256 times as much as one block. ∎

For a pack that bends its shadows with `x / (0.99 |x| + 0.15)`, that is up to 1.9 blocks right behind a render distance of 8 chunks, and 0.008 for a single block. This would hardly matter if there was nothing to compare with. But the chunks that are loaded are a square, only the circle in it is drawn (section 3), and all of them throw shadows. In the corners of the square blocks and far terrain stand in the same place, and with an error of 1.9 blocks a face lies in its own shadow.

So `PerPixel` does not take the corners of the face, but those of the one block of it that the pixel shows (`damascium_takeBlock`). Let `o` be the lowest corner of the face, `a` and `b` one block along its two axes, all three in clip space, and `p` the middle of the pixel. With `e(q) = q.xy - p q.w` as in step 3 of [far.md](far.md), 5, the pixel shows `o + s a + t b` if `e(o) + s e(a) + t e(b) = 0`, so

    s = (e(b) x e(o)) / (e(a) x e(b)),    t = (e(o) x e(a)) / (e(a) x e(b)).

Rounded down that is the block. The pack may still move its corners. If it moves the picture by a part of a pixel, for smoother edges, the pixel may lie a bit outside of the block, and the values go on in a straight line up to a quarter of a block. If the pixel is 2 pixels away from there, the pack has bent the world itself, and it gets the whole face after all.

Water is not drawn per pixel. Shorter faces would do, and with 4 blocks the same error is 0.13 blocks. But the sea is seen from the side, there 4 blocks are less than a pixel high, and every edge costs twice, because the graphics card works on squares of 2 x 2 pixels. So the faces stay as large as any other, and only a program for blocks nearby cuts them while it draws (`damascium_cut`, `FarTerrain.cutInputs`).

**Lemma 10.** *The parts of a face cover it, and no two of them overlap.* `TileMesher` lets no face go over a multiple of 16 blocks of its tile where blocks may be near. So with the place of its lowest corner modulo 16, a face covers a rectangle `[b, e)` with `0 <= b < e <= 16` along both axes. Instance `4 j + i` draws `[max(4i, b), min(4i + 4, e))` along the first axis, likewise with `j` along the second, and nothing if one of them is empty. The squares of 4 x 4 blocks cover the 16 x 16 without overlapping, so their parts inside of the face do that with the face. Any other face, longer ones as well, is drawn whole by instance 0 and not at all by the rest. ∎

It is only done up to `(n + 2) * 16` blocks along each axis for a render distance of `n` chunks, because beyond the chunks that are loaded there is nothing to compare with. `FarTerrain.parts` asks for 16 instances if any of the tile is nearer than that, and no face of a tile is nearer than the tile. The shadow of the water is cut like the water itself, so both are off by the same.

Programs that `PerPixel` refuses get whole faces of solid terrain as well.

*The shadows.* Far terrain goes into the map of shadows with the programs of the pack as well (`DistantInputs.shadowNearby`). That matters most where it is not seen: many packs darken the bottom of the sea by the water above it in that map, and without far water it was in bright sunlight right behind the last chunk. There the graphics card blends between the corners of whole faces, so by Lemma 8 they are off by up to `e` blocks to the side, and would lie in front of themselves.

**Lemma 9.** *Let `c` be the cosine of the angle between a face and the light. Moved away from the light by `e sqrt(1 - c^2) / c`, no part of it is in front of where it belongs.* One block to the side on the map, the face is at most `sqrt(1 - c^2) / c` blocks nearer to the light. So a place that is off by `e` shows a part of the face that is at most that much nearer. ∎

How large is `e`? Packs bend the map with `p / (q |p| + r)` or something close to it. Here `p` is a place on the map, `|p|` goes from 0 to 1 over the `R` blocks that it reaches, and `q + r` is about 1. Take a line that goes away from the middle by `c` and across by `s` for each step, with `c^2 + s^2 = 1`, and let `h = 1 / (q |p| + r)`. The second derivative is `-(2 c^2 q r h^3 + s^2 q h^2)` away from the middle and `-2 c s q h^2` across. But the map itself gets narrower: a step away from the middle is `r h^2` long there, one across is `h`. Divided by that, and with `k = r h`, the error grows with

    q / r * (2 c^2 k + s^2)    away from the middle,    q / r * 2 c s k    across.

Both together are at most `q (1 + k) / r`: with `y = c^2` the squares add up to `1 + (4 k^2 + 4 k - 2) y + (1 - 4 k) y^2` times `(q / r)^2`, and for `y` and `k` from 0 to 1 that is never more than `(1 + k)^2`. The part across is why this does not get small far from the middle. Let `D` be the diagonal of the face and `d` how far a corner is from the middle. No part of the face is nearer to it than `d - D`. With `q = 1` and `m = R / 10` for `r R`, less than packs have, Lemma 8 gives

    e = D^2 / (8 m) * (1 + m / (m + max(d - D, 0))),

and never more than `D`, as nothing on the face is further away from its corners. Of 120,000 random faces on six such maps none was in front of itself after that. For a single block `e` is a few hundredths of a block, for a face of 16 blocks it is 5 to 10. Its shadow begins that much later, and only where the ground it falls on is behind the render distance. Faces that the light just grazes, with `c < 0.1`, count as if `c` were 0.1. They get next to no light anyway.

Most packs limit how far away something with a shadow may be (`shadowDistanceRenderMul`), as their maps are bent the most at the edge. That counts for whole sections, nearby in `cull.csh` and here in the vertex shader. With `dh_shadow` there is no limit, as those packs ask for all of it.

What is within that limit and drawn from its blocks throws its shadow from these, no matter whether the pack shows them or far terrain at that place. So far faces there are left out of the map (`Horizon.listForShadow`). Those of one block would only repeat what is there, and those of a stand-in would lay the shadow of cells of 16 blocks on the land nearby.

*Packs that do know it* get the near plane of far terrain as `dhNearPlane`. Some take the depth for that of the game anyway and multiply the distance by 256 to make up for it, as if it began at `256 n = 12.8` blocks. So it does begin there as long as nothing gets lost (`Distance.ownNear`). Let `w` and `v` be the tangents of half the field of view, sideways and upwards. What is `t` blocks away is at least `t / sqrt(1 + w^2 + v^2)` blocks in front of the camera, and that is least in a corner of the picture. If all sections up to the `s`-th one around that of the camera are drawn from their blocks, no far face is less than `16 s` blocks away. So `s` is `12.8 sqrt(1 + w^2 + v^2) / 16`, rounded up. If one of them is missing, the depth begins at `m`.

*What is not the same as with a larger render distance.* Plants far away throw no shadow. If the programs of a pack write into images or buffers of their own, or make their own triangles, nobody knows what they would do with far faces. Then it is drawn after the pack as in section 6.
