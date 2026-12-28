package de.raindancer118.damascium.platform;

import java.util.Optional;

/** The part of the loader that changes classes with mixins, one after the other. */
public final class Transformer {
	private Transformer() {}

	/**
	 * @return NeoForge itself, which writes down what mixins change in fields that threads share without a lock. Theorem 3 of
	 * docs/proof/start.md
	 */
	public static Optional<String> guest() {
		return Optional.of("neoforge");
	}
}
