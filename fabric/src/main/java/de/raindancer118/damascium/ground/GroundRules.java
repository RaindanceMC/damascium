package de.raindancer118.damascium.ground;

import net.minecraft.world.level.levelgen.DensityFunction;

/** What decides about the blocks of a chunk. */
public interface GroundRules {
	/** @return everything that the chunk calculates with */
	Blueprint.Functions damascium$functions();

	/** @return far from 0 where there are ore veins, or null if there are none */
	DensityFunction damascium$toggle();
}
