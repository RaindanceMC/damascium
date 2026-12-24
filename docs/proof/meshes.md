# Why the meshes are the same although less is computed for them

Every step here has one reference: what the plain way gives, bit for bit. Where a test compares with that way, it is named.

**M1 (biomes).** `BiomeZoom.square` finds the cell that `BiomeManager` would for 16 blocks at once. All blocks of a 4x4 square at one height choose between the same eight cells, and the distance to
each is a sum of three squares, one per axis, added in Minecraft's order (z, y, x). The squares are computed once per axis value, so every sum has the same operands in the same order and rounds
the same way. The eight are compared in Minecraft's order with the same strict comparison, so ties go to the same one (`BiomeZoomTest`). Where all eight have the same biome, the choice does not matter
and is not made.

**M2 (blending).** `BiomeTint.blend` adds up red, green and blue in one `long`, 21 bits each. A sum has at most 15·15·255 = 57375 < 2^21, so no lane reaches the next. Multiplying by ⌈2^24/n⌉ and
dropping 24 bits is the division by n for every sum there can be (`BiomeTintTest.dividesExactly` tries all of them), the whole equals the plain average (`BiomeTintTest.blendsLikeTheAverageOfAllAround`).

**M3 (order).** `QuadPacker` sorts a group by plane with a counting sort. That is stable like the sort of (plane, index) pairs before it, so the order is the same. Gaps go before quads of one place that
would end up in two blocks of 32. Only quads at a border can, so only there it looks for the start and the end of the place. `QuadPackerTest.packsLikeThePlainWay` compares with going through quad by quad.

**M4 (faces).** `StateQuads` keeps the quads of a state instead of asking its model for every side of every block. It only does so for exactly Minecraft's three classes. `SimpleBakedModel` answers from
lists that never change. `WeightedBakedModel` picks one of its models with a random number, and the seed is set to the one of the place before every question, so all sides get the same model: picking once
per block is enough. `MultiPartBakedModel` draws one number and hands it to every part as the seed of a new generator. Both generators are Java's, so `choose` draws the same numbers. The loader or
another mod may have changed any of this. Therefore the answers are compared quad by quad with those of the model when a state is first seen (`agreesWith`), and the model keeps being asked if any differs.

**M5 (colour).** The colour of a tinted quad depends on the state, the place and the index in the quad. Quads of one block with the same index share it. Dividing the three parts of the tint by 255 once
instead of for every corner gives the same three numbers, and the order of the multiplications has not changed.

**M6 (copies).** `PackedBlocks` copies the words Minecraft stores the numbers of the blocks in, and the list of what they stand for. Nobody writes to either copy, so a worker reads the blocks as they were when the copy
was made. Lists with more than 4096 entries are those of the whole game, which never change and are not copied. `place * inverse >>> 20` is the division by the numbers per word for all 4096 places, and
`PackedBlocksTest` compares every place with asking the container, for all widths.

**M7 (rows).** `Region.rows` has one bit per block and property (air, solid, plain) for each row along x. A plain block draws nothing once it is hidden: it is solid without any liquid, or it is a liquid without any
model, and it has no block entity. A solid one is hidden if all six neighbours are solid (`isBuried`), and shifting the row by one gives the neighbours in x, the four rows around it the others. Whatever
is not plain goes through the same questions as before.

**M8 (light).** What a block does with light only depends on its state, unless its class comes from another mod or its shape depends on the place (`BlockTraits.cell` is 0 then, and the block is asked). So it is worked out once
per state, the light from outside is added on first use, and the upper half of the same number holds the shade as the float it was. The light engine replaces the data of a section instead of changing it. That is
what Minecraft's own builders rely on too, so holding on to it for one mesh reads the same as asking again.

**M9 (liquids).** `HiddenLiquids.hidden` for rows asks the same as for one block, with the answers of 21 blocks side by side: the same liquid above, and the same liquid or a full block on the other five sides
(`HiddenLiquidsTest.rowsAreAnsweredLikeSingleBlocks`). Only liquids of Minecraft's own that no other mod draws take part.

**M10 (lakes).** `LiquidSurface` lets Minecraft draw a block of still water or lava once per light and colour and copies it to the others. It does so only for sources with the same state on all eight sides, air above all
nine, and the same liquid or a full block below. What `LiquidBlockRenderer` reads there: the liquids around (the same everywhere, so every height is that of a source and nothing flows), the light of the block and of
the one above, the colour of the water at the place, the shade of a side facing up, and the block's place in the section, which it adds to the corners. Light and colour are the key, the shade belongs to the world. The
sum of the height 8/9 - 0.001 and up to 15 blocks rounds to the same 1/2048 of a block at every height (0.397 behind the point, the error is below 0.01), so moving the stored corners gives what drawing there gives
(`LiquidSurfaceTest`, `MeshSinkTest.copiesLookLikeDrawnThere`). Another mod may have changed the renderer: a copy is only used after two different places gave the same result, and a liquid that did not is always drawn by Minecraft.
