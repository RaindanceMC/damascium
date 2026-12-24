package de.raindancer118.damascium.shaders;

/** The parts of a program in the order in which they run, with the endings of their files. */
public enum Stage {
	VERTEX(".vsh"), CONTROL(".tcs"), EVALUATION(".tes"), GEOMETRY(".gsh"), FRAGMENT(".fsh"), COMPUTE(".csh");

	final String ending;

	Stage(String ending) {
		this.ending = ending;
	}
}
