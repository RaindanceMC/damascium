package de.raindancer118.damascium.shaders;

/** A pack cannot be loaded or a shader cannot be built. The message says which file and what is wrong. */
public final class PackException extends RuntimeException {
	public PackException(String message) {
		super(message);
	}

	public PackException(String message, Throwable cause) {
		super(message, cause);
	}
}
