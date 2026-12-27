package de.raindancer118.damascium.ground;

import java.util.List;
import net.minecraft.SharedConstants;
import net.minecraft.core.Holder;
import net.minecraft.core.HolderLookup;
import net.minecraft.core.registries.Registries;
import net.minecraft.data.registries.VanillaRegistries;
import net.minecraft.resources.ResourceKey;
import net.minecraft.server.Bootstrap;
import net.minecraft.world.level.LevelHeightAccessor;
import net.minecraft.world.level.biome.Biome;
import net.minecraft.world.level.dimension.LevelStem;
import net.minecraft.world.level.levelgen.NoiseBasedChunkGenerator;
import net.minecraft.world.level.levelgen.RandomState;
import net.minecraft.world.level.levelgen.densityfunction.SamplerContext;
import net.minecraft.world.level.levelgen.presets.WorldPreset;
import net.minecraft.world.level.levelgen.presets.WorldPresets;

/** A world of Minecraft without a server. */
record Planet(NoiseBasedChunkGenerator generator, RandomState random) {
	static final LevelHeightAccessor HEIGHT = LevelHeightAccessor.create(-64, 384);

	private static final HolderLookup.Provider KNOWN;

	static {
		SharedConstants.tryDetectVersion();
		Bootstrap.bootStrap();
		KNOWN = VanillaRegistries.createWorldLookup();
	}

	static Planet of(ResourceKey<WorldPreset> preset, long seed) {
		var dimensions = KNOWN.lookupOrThrow(Registries.WORLD_PRESET).getOrThrow(preset).value().createWorldDimensions().dimensions();
		var generator = (NoiseBasedChunkGenerator) dimensions.get(LevelStem.OVERWORLD).generator();
		return new Planet(generator, RandomState.createForGenerator(KNOWN.lookupOrThrow(Registries.NOISE), seed, generator, HEIGHT));
	}

	static Planet overworld(long seed) {
		return of(WorldPresets.NORMAL, seed);
	}

	GuessedLand land() {
		return new GuessedLand(generator.generatorSettings().value(), random, generator.getBiomeSource());
	}

	/** Minecraft's own answer for one place, which takes it as long as a part of a chunk. */
	int height(int x, int z) {
		var column = generator.getBaseColumn(x, z, HEIGHT, random);
		int y = HEIGHT.getMaxY();
		while (y >= HEIGHT.getMinY() && !column.isSolid(y)) {
			y--;
		}
		return y + 1;
	}

	Holder<Biome> biome(int x, int y, int z) {
		var climate = random.createClimateSampler(SamplerContext.EMPTY_UNCACHED);
		return generator.getBiomeSource().createResolver(climate).getNoiseBiome(x >> 2, y >> 2, z >> 2);
	}

	/** One that belongs to this world. Those of a registry only compare as the same object. */
	Holder<Biome> biome(ResourceKey<Biome> name) {
		return KNOWN.lookupOrThrow(Registries.BIOME).getOrThrow(name);
	}

	List<Holder.Reference<Biome>> biomes() {
		return KNOWN.lookupOrThrow(Registries.BIOME).listElements().toList();
	}
}
