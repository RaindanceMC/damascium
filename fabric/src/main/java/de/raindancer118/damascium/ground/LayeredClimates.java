package de.raindancer118.damascium.ground;

/**
 * The list of climates of a dimension, which prepares its {@link BiomeLayers} when the first new chunk asks for them. Implemented by
 * {@code Climate.ParameterList}.
 */
public interface LayeredClimates {
	/** @return null if the search by layers is not possible for this list */
	BiomeLayers<?> damascium$layers();
}
