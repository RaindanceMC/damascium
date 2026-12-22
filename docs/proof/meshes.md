# Why the meshes are the same although less is computed for them

Every step here has one reference: what the plain way gives, bit for bit. Where a test compares with that way, it is named.

**M1 (biomes).** `Zoom.square` finds the cell that `BiomeManager` would for 16 blocks at once. All blocks of a 4x4 square at one height choose between the same eight cells, and the distance to
each is a sum of three squares, one per axis, added in Minecraft's order (z, y, x). The squares are computed once per axis value, so every sum has the same operands in the same order and rounds
the same way. The eight are compared in Minecraft's order with the same strict comparison, so ties go to the same one (`ZoomTest`). Where all eight have the same biome, the choice does not matter
and is not made.

**M2 (blending).** `Tint.blend` adds up red, green and blue in one `long`, 21 bits each. A sum has at most 15·15·255 = 57375 < 2^21, so no lane reaches the next. Multiplying by ⌈2^24/n⌉ and
dropping 24 bits is the division by n for every sum there can be (`TintTest.dividesExactly` tries all of them), the whole equals the plain average (`TintTest.blendsLikeTheAverageOfAllAround`).

**M3 (order).** `Packer` sorts a group by plane with a counting sort. That is stable like the sort of (plane, index) pairs before it, so the order is the same. Gaps go before quads of one place that
would end up in two blocks of 32. Only quads at a border can, so only there it looks for the start and the end of the place. `PackerTest.packsLikeThePlainWay` compares with going through quad by quad.

**M4 (faces).** `Faces` keeps the quads of a state instead of asking its model for every side of every block. It only does so for exactly Minecraft's three classes. `SimpleBakedModel` answers from
lists that never change. `WeightedBakedModel` picks one of its models with a random number, and the seed is set to the one of the place before every question, so all sides get the same model: picking once
per block is enough. `MultiPartBakedModel` draws one number and hands it to every part as the seed of a new generator. Both generators are Java's, so `choose` draws the same numbers. The loader or
another mod may have changed any of this. Therefore the answers are compared quad by quad with those of the model when a state is first seen (`agreesWith`), and the model keeps being asked if any differs.

**M5 (colour).** The colour of a tinted quad depends on the state, the place and the index in the quad. Quads of one block with the same index share it. Dividing the three parts of the tint by 255 once
instead of for every corner gives the same three numbers, and the order of the multiplications has not changed.
