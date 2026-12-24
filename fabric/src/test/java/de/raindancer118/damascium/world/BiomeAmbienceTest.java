package de.raindancer118.damascium.world;

import static org.junit.jupiter.api.Assertions.assertEquals;

import java.util.List;
import java.util.Random;
import net.minecraft.core.Holder;
import net.minecraft.core.IdMapper;
import net.minecraft.data.registries.VanillaRegistries;
import net.minecraft.core.registries.Registries;
import net.minecraft.world.level.biome.Biome;
import net.minecraft.world.level.biome.Biomes;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.chunk.LevelChunkSection;
import net.minecraft.world.level.chunk.PalettedContainer;
import org.junit.jupiter.api.Test;

class BiomeAmbienceTest {
	@Test
	void noticesEveryBiomeWithParticles() {
		Chunks.HEIGHT.getHeight();
		var known = VanillaRegistries.createLookup().lookupOrThrow(Registries.BIOME);
		var quiet = known.listElements().filter(biome -> biome.value().getAmbientParticle().isEmpty()).toList();
		var floating = known.listElements().filter(biome -> biome.value().getAmbientParticle().isPresent()).toList();
		assertEquals(4, floating.size());
		var ids = new IdMapper<Holder<Biome>>();
		known.listElements().forEach(ids::add);
		var random = new Random(6);
		for (int round = 0; round < 3000; round++) {
			var ambience = new BiomeAmbience(known.getOrThrow(Biomes.PLAINS));
			boolean expected = false;
			for (int chunk = 0; chunk < 3; chunk++) {
				var sections = new LevelChunkSection[4];
				for (int i = 0; i < sections.length; i++) {
					var biomes = new PalettedContainer<Holder<Biome>>(ids, pick(quiet, random), PalettedContainer.Strategy.SECTION_BIOMES);
					int kinds = random.nextInt(12);
					for (int k = 0; k < kinds; k++) {
						biomes.getAndSetUnchecked(random.nextInt(4), random.nextInt(4), random.nextInt(4), pick(quiet, random));
					}
					if (random.nextInt(40) == 0) {
						biomes.getAndSetUnchecked(random.nextInt(4), random.nextInt(4), random.nextInt(4), pick(floating, random));
						expected = true;
					}
					sections[i] = new LevelChunkSection(new PalettedContainer<>(Block.BLOCK_STATE_REGISTRY, Blocks.AIR.defaultBlockState(),
							PalettedContainer.Strategy.SECTION_STATES), biomes);
				}
				ambience.addBiomes(sections);
				assertEquals(expected, ambience.mayHaveParticles());
			}
		}
	}

	private static Holder<Biome> pick(List<Holder.Reference<Biome>> from, Random random) {
		return from.get(random.nextInt(from.size()));
	}
}
