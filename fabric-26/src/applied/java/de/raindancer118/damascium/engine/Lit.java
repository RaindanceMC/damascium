package de.raindancer118.damascium.engine;

import de.raindancer118.damascium.Nowhere;
import net.minecraft.world.level.CardinalLighting;

/** Where the sides of blocks are as bright as in one of the dimensions. */
abstract class Lit extends Nowhere {
	abstract boolean isNether();

	@Override
	public CardinalLighting cardinalLighting() {
		return isNether() ? CardinalLighting.NETHER : CardinalLighting.DEFAULT;
	}
}
