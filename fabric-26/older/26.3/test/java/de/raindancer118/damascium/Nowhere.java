package de.raindancer118.damascium;

import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Holder;
import net.minecraft.world.level.biome.Biome;
import net.minecraft.world.level.biome.BiomeManager;

/** A level for tests that make it without its constructor and answer everything themselves. */
public abstract class Nowhere extends ClientLevel {
	/** Set on first use, no constructor does it. */
	private BiomeManager manager;

	protected Nowhere() {
		super(null, null, null, null, 0, 0, null, false, 0, 0);
	}

	/** @return what is there without a chunk */
	protected Holder<Biome> anywhere() {
		throw new UnsupportedOperationException();
	}

	@Override
	public Holder<Biome> getUncachedNoiseBiome(int x, int y, int z) {
		return anywhere();
	}

	@Override
	public BiomeManager getBiomeManager() {
		if (manager == null) {
			manager = new BiomeManager(this::getNoiseBiome, 0x26_3);
		}
		return manager;
	}

	/** @return what Minecraft colours the block with */
	public Biome biomeOf(int x, int y, int z) {
		return getBiomeManager().getBiome(new BlockPos(x, y, z)).value();
	}
}
