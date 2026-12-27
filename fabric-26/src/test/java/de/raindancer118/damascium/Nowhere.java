package de.raindancer118.damascium;

import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.core.Holder;
import net.minecraft.world.level.biome.Biome;

/** A level for tests that make it without its constructor and answer everything themselves. */
public abstract class Nowhere extends ClientLevel {
	protected Nowhere() {
		super(null, null, null, null, 0, 0, null, 0);
	}

	/** @return what is there without a chunk */
	protected Holder<Biome> anywhere() {
		throw new UnsupportedOperationException();
	}

	@Override
	public Holder<Biome> getUncachedBiome(int x, int y, int z) {
		return anywhere();
	}

	/** @return what Minecraft colours the block with */
	public Biome biomeOf(int x, int y, int z) {
		return getBiome(x, y, z).value();
	}
}
