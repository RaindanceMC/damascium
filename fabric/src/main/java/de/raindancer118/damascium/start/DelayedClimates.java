package de.raindancer118.damascium.start;

import net.minecraft.world.level.biome.Climate;

/** A list of climates whose search tree may still be under construction on another thread. Implemented by {@code Climate.ParameterList}. */
public interface DelayedClimates {
	/** @return the tree, after waiting for it if necessary */
	Climate.RTree<?> damascium$tree();
}
