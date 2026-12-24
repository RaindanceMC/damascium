package de.raindancer118.damascium.platform;

import java.util.Optional;

/** The part of the loader that changes classes with mixins, one after the other. */
public final class Transformer {
	private Transformer() {}

	/**
	 * Not looked into, because the lists of classes are for the names on Fabric.
	 * @return somebody whose code may load classes while the transformer is busy with another one
	 */
	public static Optional<String> guest() {
		return Optional.of("neoforge");
	}
}
