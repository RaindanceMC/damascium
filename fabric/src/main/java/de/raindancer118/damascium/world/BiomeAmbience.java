package de.raindancer118.damascium.world;

import net.minecraft.core.Holder;
import net.minecraft.world.level.biome.Biome;
import net.minecraft.world.level.chunk.LevelChunkSection;

/**
 * Whether any biome that ever arrived in this level lets particles float through the air, like the forests of the nether do.
 * Minecraft looks up the biome of 1334 places in every tick to find out. See docs/proof/world.md, theorem 6.
 */
public final class BiomeAmbience {
	public interface Holding {
		BiomeAmbience damascium$ambience();
	}

	private boolean floats;

	/** @param elsewhere the biome of places without a chunk */
	public BiomeAmbience(Holder<Biome> elsewhere) {
		floats = floats(elsewhere);
	}

	public void arrive(LevelChunkSection[] sections) {
		for (int i = 0; i < sections.length && !floats; i++) {
			var biomes = sections[i].getBiomes();
			// Large palettes are the one of the whole game and say nothing
			if (biomes.maybeHas(BiomeAmbience::floats)) {
				biomes.getAll(biome -> floats |= floats(biome));
			}
		}
	}

	public boolean mayFloat() {
		return floats;
	}

	private static boolean floats(Holder<Biome> biome) {
		return biome.value().getAmbientParticle().isPresent();
	}
}
