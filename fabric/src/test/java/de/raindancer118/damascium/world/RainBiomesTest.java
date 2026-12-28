package de.raindancer118.damascium.world;

import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Random;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Holder;
import net.minecraft.core.registries.Registries;
import net.minecraft.data.registries.VanillaRegistries;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.biome.Biome;
import net.minecraft.world.level.biome.BiomeManager;
import org.junit.jupiter.api.Test;

class RainBiomesTest {
	@Test
	void findsTheBiomeMinecraftFinds() {
		Chunks.HEIGHT.getHeight();
		List<Holder<Biome>> kinds = VanillaRegistries.createLookup().lookupOrThrow(Registries.BIOME).listElements()
				.<Holder<Biome>>map(biome -> biome).toList();
		var random = new Random(14);
		for (int round = 0; round < 30; round++) {
			Map<Long, Integer> chunks = new HashMap<>();
			var source = new BiomeManager((x, y, z) -> {
				var chunk = chunks.get(ChunkPos.asLong(x >> 2, z >> 2));
				return kinds.get(chunk == null ? 0 : Math.floorMod(chunk * 31 + x * 7 + z * 3 + (y >> 1), kinds.size()));
			}, random.nextLong());
			var known = new RainBiomes();
			double eyeX = random.nextInt(40) - 20, eyeY = 60, eyeZ = random.nextInt(40) - 20;
			int searches = 0, asked = 0;
			for (int frame = 0; frame < 300; frame++) {
				if (random.nextInt(4) == 0) {
					int x = random.nextInt(9) - 4, z = random.nextInt(9) - 4;
					if (random.nextInt(3) == 0) {
						chunks.remove(ChunkPos.asLong(x, z));
					} else {
						chunks.put(ChunkPos.asLong(x, z), random.nextInt(1000));
					}
					known.invalidateChunk(x, z);
				}
				if (random.nextInt(50) == 0) {
					chunks.clear();
					known.clear();
				}
				eyeX += random.nextGaussian() * 0.4;
				eyeY += random.nextInt(5) == 0 ? random.nextGaussian() : 0;
				eyeZ += random.nextGaussian() * 0.4;
				var pos = new BlockPos.MutableBlockPos();
				known.lookAt((int) eyeY);
				// Drops fall at any height, and what they ask in between changes nothing
				pos.set(eyeX, eyeY + 1 + random.nextInt(9), eyeZ);
				known.put(pos, kinds.get(random.nextInt(kinds.size())));
				assertNull(known.get(pos));
				for (int z = (int) eyeZ - 10; z <= (int) eyeZ + 10; z++) {
					for (int x = (int) eyeX - 10; x <= (int) eyeX + 10; x++) {
						pos.set(x, eyeY, z);
						asked++;
						var found = known.get(pos);
						if (found == null) {
							searches++;
							found = source.getBiome(pos);
							known.put(pos, found);
						}
						assertSame(source.getBiome(pos), found);
					}
				}
			}
			assertTrue(searches < asked / 2, searches + " of " + asked);
		}
	}
}
