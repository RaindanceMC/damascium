# Why the meshes are the same although less is computed for them

Every step here has one reference: what the plain way gives, bit for bit. Where a test compares with that way, it is named.

**M1 (biomes).** `Zoom.square` finds the cell that `BiomeManager` would for 16 blocks at once. All blocks of a 4x4 square at one height choose between the same eight cells, and the distance to
each is a sum of three squares, one per axis, added in Minecraft's order (z, y, x). The squares are computed once per axis value, so every sum has the same operands in the same order and rounds
the same way. The eight are compared in Minecraft's order with the same strict comparison, so ties go to the same one (`ZoomTest`). Where all eight have the same biome, the choice does not matter
and is not made.

**M2 (blending).** `Tint.blend` adds up red, green and blue in one `long`, 21 bits each. A sum has at most 15·15·255 = 57375 < 2^21, so no lane reaches the next. Multiplying by ⌈2^24/n⌉ and
dropping 24 bits is the division by n for every sum there can be (`TintTest.dividesExactly` tries all of them), the whole equals the plain average (`TintTest.blendsLikeTheAverageOfAllAround`).
