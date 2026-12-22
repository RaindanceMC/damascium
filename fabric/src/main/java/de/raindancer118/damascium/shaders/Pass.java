package de.raindancer118.damascium.shaders;

import java.util.Locale;

/** The steps that work on the whole screen, in the order of a frame. Each holds up to 100 programs, the first without a number. */
public enum Pass {
	SETUP, BEGIN, SHADOWCOMP, PREPARE, DEFERRED, COMPOSITE;

	static final int MOST = 100;

	String file(int index) {
		String name = name().toLowerCase(Locale.ROOT);
		return index == 0 ? name : name + index;
	}
}
