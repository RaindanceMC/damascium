package de.raindancer118.damascium.ground;

import net.minecraft.world.level.levelgen.DensityFunction;

/**
 * The functions that a chunk computes its ground with. Implemented by {@code NoiseChunk}, so that {@link NoiseFill} can ask for limits of
 * them.
 */
public interface GroundRules {
	Blueprint.Functions damascium$functions();

	/** @return the function that is far from 0 where there are ore veins, or null if the dimension has none */
	DensityFunction damascium$veinToggle();
}
