package de.raindancer118.damascium.platform;

import java.util.Optional;

/** The part of the loader that changes classes with mixins, one after the other. */
public final class Transformer {
	private Transformer() {}

	/** @return somebody whose code may load classes while the transformer is busy with another one. NeoForge itself: nobody has proven otherwise */
	public static Optional<String> guest() {
		return Optional.of("neoforge");
	}
}
