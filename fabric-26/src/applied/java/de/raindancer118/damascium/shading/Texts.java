package de.raindancer118.damascium.shading;

/** Lets the tests of other packages have what only this one knows. */
public final class Texts {
	private Texts() {}

	/** See {@link Sources#lines}. */
	public static String lines(String text) {
		return Sources.lines(text);
	}
}
