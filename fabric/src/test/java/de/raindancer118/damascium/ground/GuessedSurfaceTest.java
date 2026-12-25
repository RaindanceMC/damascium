package de.raindancer118.damascium.ground;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.HashMap;
import java.util.Map;
import java.util.Random;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Holder;
import net.minecraft.resources.ResourceKey;
import net.minecraft.world.level.biome.Biome;
import net.minecraft.world.level.biome.Biomes;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.levelgen.Heightmap;
import org.junit.jupiter.api.Test;

class GuessedSurfaceTest {
	private static final int SEA = 63;

	private final Planet planet = Planet.overworld(7);
	private final GuessedLand land = GuessedLandTest.land(planet);
	private final GuessedSurface surface = new GuessedSurface(planet.generator, planet.random, planet.height, planet.biomes());

	private void assertGround(ResourceKey<Biome> biome, Block top, Block soil, Block rock) {
		var cover = surface.of(planet.biome(biome), land, 300, -500);
		assertEquals(top, cover.top().getBlock(), biome + " on top");
		assertEquals(soil, cover.soil().getBlock(), biome + " below");
		assertEquals(rock, cover.rock().getBlock(), biome + " deep down");
	}

	@Test
	void everyBiomeHasItsOwnGround() {
		assertGround(Biomes.PLAINS, Blocks.GRASS_BLOCK, Blocks.DIRT, Blocks.STONE);
		assertGround(Biomes.DESERT, Blocks.SAND, Blocks.SAND, Blocks.SANDSTONE);
		assertGround(Biomes.SNOWY_SLOPES, Blocks.SNOW_BLOCK, Blocks.SNOW_BLOCK, Blocks.STONE);
		assertGround(Biomes.JAGGED_PEAKS, Blocks.SNOW_BLOCK, Blocks.STONE, Blocks.STONE);
		assertGround(Biomes.GROVE, Blocks.SNOW_BLOCK, Blocks.DIRT, Blocks.STONE);
		assertGround(Biomes.MUSHROOM_FIELDS, Blocks.MYCELIUM, Blocks.DIRT, Blocks.STONE);
		assertGround(Biomes.MANGROVE_SWAMP, Blocks.MUD, Blocks.MUD, Blocks.STONE);
	}

	@Test
	void theFloorOfTheSeaIsNoMeadow() {
		assertEquals(Blocks.GRAVEL, surface.of(planet.biome(Biomes.OCEAN), land, 0, 0).bed().getBlock());
		assertEquals(Blocks.SAND, surface.of(planet.biome(Biomes.WARM_OCEAN), land, 0, 0).bed().getBlock());
	}

	/** Against chunks that Minecraft makes. */
	@Test
	void mostOfTheGroundIsWhatItWillBe() {
		var random = new Random(9);
		Map<Holder<Biome>, GuessedSurface.Cover> covers = new HashMap<>();
		int same = 0;
		int count = 0;
		for (int i = 0; i < 80; i++) {
			var chunk = planet.empty(random.nextInt(2000) - 1000, random.nextInt(2000) - 1000);
			planet.addBiomes(chunk);
			planet.addStone(chunk);
			planet.addSurface(chunk, planet.around(chunk));
			for (int column = 0; column < 256; column += 37) {
				int x = chunk.getPos().getBlockX(column >> 4);
				int z = chunk.getPos().getBlockZ(column & 15);
				int y = chunk.getHeight(Heightmap.Types.OCEAN_FLOOR_WG, x, z);
				var cover = covers.computeIfAbsent(land.biome(x, y, z), biome -> surface.of(biome, land, x, z));
				int depth = SEA - (y + 1);
				var guess = depth <= 0 ? cover.top() : depth <= GuessedSurface.SHALLOW ? cover.soil() : cover.bed();
				same += guess.is(chunk.getBlockState(new BlockPos(x, y, z)).getBlock()) ? 1 : 0;
				count++;
			}
		}
		assertTrue(same > count * 0.9, same + " of " + count + " are the same");
	}
}
