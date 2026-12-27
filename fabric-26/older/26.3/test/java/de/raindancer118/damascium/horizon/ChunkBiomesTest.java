package de.raindancer118.damascium.horizon;

import static org.junit.jupiter.api.Assertions.assertEquals;

import java.util.Random;
import net.minecraft.core.BlockPos;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.NbtOps;
import net.minecraft.world.level.biome.BiomeManager;
import org.junit.jupiter.api.Test;

class ChunkBiomesTest {
	private static final int BOTTOM = -4;
	private static final int[] KINDS = {1, 14, 40, 200};

	@Test
	void biomesAreThoseOfMinecraft() {
		var biomes = AllBiomes.load(false);
		var world = new ChunkBlocks.World(biomes, 5, true, BOTTOM, KINDS.length);
		var tag = ChunkBlocksTest.chunk(biomes, new Random(4), KINDS);
		var chunk = ChunkBlocks.of(tag, world).orElseThrow();
		var codec = ChunkBiomes.codec(ChunkBiomes.containers(biomes));
		var cells = tag.getListOrEmpty("sections").stream()
				.map(section -> codec.parse(NbtOps.INSTANCE, ((CompoundTag) section).get("biomes")).getOrThrow()).toList();
		var minecraft = new BiomeManager((x, y, z) -> {
			int height = Math.clamp(y - 4 * BOTTOM, 0, 4 * KINDS.length - 1);
			return cells.get(height / 4).get(Math.clamp(x + 12, 0, 3), height % 4, Math.clamp(z - 28, 0, 3));
		}, 5);

		for (int y = 0; y < 16 * KINDS.length; y += 3) {
			for (int column = 0; column < 256; column++) {
				var place = new BlockPos(column % 16 - 48, 16 * BOTTOM + y, column / 16 + 112);
				assertEquals(biomes.getId(minecraft.getBiome(place).value()), chunk.biome(column % 16, y, column / 16));
			}
		}
	}
}
