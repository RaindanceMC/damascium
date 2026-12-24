package de.raindancer118.damascium.start;

import net.minecraft.world.level.biome.Climate;

/** A list of climates whose tree may still be growing. */
public interface DelayedClimates {
	/** @return the tree as soon as it is there */
	Climate.RTree<?> damascium$tree();
}
