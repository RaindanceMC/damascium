package de.raindancer118.damascium.ground;

/** A list of climates that sorts itself by depth once somebody makes new land with it. */
public interface Layered {
	/** @return null if that is not possible */
	Layers<?> damascium$layers();
}
