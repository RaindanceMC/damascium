package de.raindancer118.damascium.engine;

import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.core.Holder;
import net.minecraft.world.level.biome.Biome;

/** The biomes of all blocks that colours in one section are blended from. */
final class SectionBiomes {
	private static final int WIDEST = 16 + 2 * BiomeTint.MOST_RADIUS;
	/** Minecraft shifts biome borders by up to half a cell of 4 blocks, so a block may take the biome of the next one. */
	private static final int CELLS = (WIDEST + 3) / 4 + 2;
	private static final int LAYERS = 6;

	private final Holder<?>[] cells = new Holder<?>[CELLS * CELLS * LAYERS];
	private final BiomeZoom zoom = new BiomeZoom(CELLS, LAYERS);
	private final int[] nearest = new int[16];
	private ClientLevel level;
	private int startX;
	private int startY;
	private int startZ;
	private int radius;
	private int cellX;
	private int cellY;
	private int cellZ;

	/** Reads nothing yet, most sections have no colours at all. */
	void open(ClientLevel level, int startX, int startY, int startZ, int radius) {
		this.level = level;
		this.startX = startX;
		this.startY = startY;
		this.startZ = startZ;
		this.radius = Math.min(radius, BiomeTint.MOST_RADIUS);
	}

	/**
	 * Has to be called before {@link #read}.
	 * @return what all blocks have, or null if there is more than one biome
	 */
	Biome only() {
		cellX = startX - radius - 2 >> 2;
		cellY = startY - 2 >> 2;
		cellZ = startZ - radius - 2 >> 2;
		zoom.open(level.getBiomeManager().biomeZoomSeed, cellX, cellY, cellZ);
		int width = (startX + 15 + radius - 2 >> 2) + 2 - cellX;
		var only = level.getNoiseBiome(cellX, cellY, cellZ);
		for (int y = 0; y < LAYERS; y++) {
			for (int z = 0; z < width; z++) {
				for (int x = 0; x < width; x++) {
					var biome = level.getNoiseBiome(cellX + x, cellY + y, cellZ + z);
					cells[(y * CELLS + z) * CELLS + x] = biome;
					if (biome != only) {
						only = null;
					}
				}
			}
		}
		return only == null ? null : only.value();
	}

	/**
	 * Reads one layer.
	 * @param before which layer is in there already, or -1.
	 * @param radius the same as before
	 */
	void read(int y, int before, int radius, Biome[] biomes) {
		int width = 16 + 2 * radius;
		int height = startY + y - 2;
		// Where all biomes around are the same, so are those of the last layer
		boolean known = before >= 0 && startY + before - 2 >> 2 == height >> 2;
		int fromX = startX - radius - 2;
		int fromZ = startZ - radius - 2;
		for (int z = fromZ >> 2; z <= fromZ + width - 1 >> 2; z++) {
			for (int x = fromX >> 2; x <= fromX + width - 1 >> 2; x++) {
				int first = (((height >> 2) - cellY) * CELLS + z - cellZ) * CELLS + x - cellX;
				boolean same = isSame(first);
				if (same && known) {
					continue;
				}
				if (!same) {
					zoom.square(first, height & 3, nearest);
				}
				for (int blockZ = Math.max(0, (z << 2) - fromZ), endZ = Math.min(width, (z + 1 << 2) - fromZ); blockZ < endZ; blockZ++) {
					for (int blockX = Math.max(0, (x << 2) - fromX),
							endX = Math.min(width, (x + 1 << 2) - fromX); blockX < endX; blockX++) {
						int cell = same ? first : nearest[(fromZ + blockZ & 3) << 2 | fromX + blockX & 3];
						biomes[blockZ * width + blockX] = biome(cell);
					}
				}
			}
		}
	}

	/** @return whether all eight cells a block in between can take its biome from have the same */
	private boolean isSame(int first) {
		var biome = cells[first];
		return biome == cells[first + 1] && biome == cells[first + CELLS] && biome == cells[first + CELLS + 1]
				&& biome == cells[first + CELLS * CELLS]
				&& biome == cells[first + CELLS * CELLS + 1] && biome == cells[first + CELLS * CELLS + CELLS]
				&& biome == cells[first + CELLS * CELLS + CELLS + 1];
	}

	@SuppressWarnings("unchecked")
	private Biome biome(int cell) {
		return ((Holder<Biome>) cells[cell]).value();
	}
}
