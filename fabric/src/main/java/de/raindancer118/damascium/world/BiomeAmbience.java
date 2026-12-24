package de.raindancer118.damascium.world;

import net.minecraft.core.Holder;
import net.minecraft.world.level.biome.Biome;
import net.minecraft.world.level.chunk.LevelChunkSection;

/**
 * Remembers whether any biome that ever arrived in this level has ambient particles, like the forests of the nether do. Minecraft looks up
 * the biome of 1334 places in every tick to find out, and in most levels the answer is always no. Theorem 6 of docs/proof/world.md.
 */
public final class BiomeAmbience {
	/** Implemented by {@code ClientLevel}. */
	public interface Holding {
		BiomeAmbience damascium$ambience();
	}

	private boolean hasParticles;

	/** @param fallback the biome of places without a chunk */
	public BiomeAmbience(Holder<Biome> fallback) {
		hasParticles = hasParticles(fallback);
	}

	public void addBiomes(LevelChunkSection[] sections) {
		for (int i = 0; i < sections.length && !hasParticles; i++) {
			var biomes = sections[i].getBiomes();
			// The global palette answers yes to everything, so the entries themselves decide
			if (biomes.maybeHas(BiomeAmbience::hasParticles)) {
				biomes.getAll(biome -> hasParticles |= hasParticles(biome));
			}
		}
	}

	/** @return false if no place in the level can have ambient particles */
	public boolean mayHaveParticles() {
		return hasParticles;
	}

	private static boolean hasParticles(Holder<Biome> biome) {
		return biome.value().getAmbientParticle().isPresent();
	}
}
