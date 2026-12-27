package de.raindancer118.damascium.engine;

import java.util.Arrays;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.core.Holder;
import net.minecraft.world.level.biome.Biome;
import net.minecraft.world.level.chunk.LevelChunk;
import net.minecraft.world.level.chunk.PalettedContainerRO;

/** The biomes of all blocks that colours in one section are blended from. Chunks store them block by block. */
final class SectionBiomes {
	private static final int MIDDLE = 4;
	private final PalettedContainerRO<Holder<Biome>>[] sections;
	/** What a whole section has, or null if there is more than one biome in it. */
	private final Biome[] uniform = new Biome[9];
	private final int startX;
	private final int startZ;
	private final ClientLevel level;
	private final int radius;

	/**
	 * @param chunks the chunk itself and its eight neighbours, by row
	 * @param y of the section
	 * @param radius how far colours are blended
	 */
	@SuppressWarnings("unchecked")
	SectionBiomes(ClientLevel level, LevelChunk[] chunks, int x, int y, int z, int radius) {
		this.level = level;
		this.radius = radius;
		startX = x << 4;
		startZ = z << 4;
		sections = new PalettedContainerRO[9];
		for (int column = 0; column < 9; column++) {
			var chunk = chunks[column];
			// Chunks replace the container when they get new biomes
			sections[column] = chunk == null || chunk.isEmpty() ? null : chunk.getSection(chunk.getSectionIndexFromSectionY(y)).getBiomes();
		}
	}

	/**
	 * Has to be called before {@link #read}.
	 * @return what all blocks have, or null if there is more than one biome
	 */
	Biome only() {
		boolean same = true;
		for (int column = 0; column < 9; column++) {
			if (radius == 0 && column != MIDDLE) {
				continue;
			}
			var section = sections[column];
			if (section == null) {
				uniform[column] = level.getUncachedBiome(startX + (column % 3 - 1) * 16, 0, startZ + (column / 3 - 1) * 16).value();
			} else {
				uniform[column] = section.bitsPerEntry() == 0 ? section.get(0, 0, 0).value() : null;
			}
			same &= uniform[column] != null && uniform[column] == uniform[radius == 0 ? MIDDLE : 0];
		}
		return same ? uniform[MIDDLE] : null;
	}

	/**
	 * Reads one layer.
	 * @param before which layer is in there already, or -1
	 */
	void read(int y, int before, int radius, Biome[] biomes) {
		int width = 16 + 2 * radius;
		for (int row = 0; row < 3; row++) {
			int fromZ = Math.max(0, (row - 1) * 16 + radius);
			int toZ = Math.min(width, row * 16 + radius);
			for (int column = 0; column < 3; column++) {
				var all = uniform[row * 3 + column];
				if (all != null && before >= 0) {
					continue;
				}
				int fromX = Math.max(0, (column - 1) * 16 + radius);
				int toX = Math.min(width, column * 16 + radius);
				var section = sections[row * 3 + column];
				for (int z = fromZ; z < toZ; z++) {
					if (all != null) {
						Arrays.fill(biomes, z * width + fromX, z * width + toX, all);
						continue;
					}
					Holder<Biome> last = null;
					Biome biome = null;
					for (int x = fromX; x < toX; x++) {
						var here = section.get(x - radius & 15, y, z - radius & 15);
						if (here != last) {
							last = here;
							biome = here.value();
						}
						biomes[z * width + x] = biome;
					}
				}
			}
		}
	}
}
