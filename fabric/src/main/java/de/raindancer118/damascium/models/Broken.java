package de.raindancer118.damascium.models;

/** Something in a resource pack cannot be read. Says what, not where in Damascium. */
final class Broken extends RuntimeException {
	Broken(String reason) {
		super(reason, null, false, false);
	}
}
