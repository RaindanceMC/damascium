package de.raindancer118.damascium.ground;

import static org.junit.jupiter.api.Assertions.assertEquals;

import net.minecraft.resources.ResourceKey;
import net.minecraft.world.level.biome.Biome;
import net.minecraft.world.level.biome.Biomes;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import org.junit.jupiter.api.Test;

class GuessedSurfaceTest {
	private final Planet planet = Planet.overworld(7);
	private final GuessedLand land = planet.land();
	private final GuessedSurface surface = new GuessedSurface(planet.generator(), planet.random());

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
}
