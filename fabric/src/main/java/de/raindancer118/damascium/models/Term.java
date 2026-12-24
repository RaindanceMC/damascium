package de.raindancer118.damascium.models;

/** A part of an expression that is worked out once, however often it is used. {@link Terms} makes sure that there are no two alike. */
final class Term {
	enum Kind { CONSTANT, INPUT, LOAD, CALL, CHOICE }

	private static final Term[] NOTHING = {};

	final int id;
	final Kind kind;
	/**
	 * CONSTANT: the value, 0 or 1 if it is a truth. INPUT: the method of {@link EntityMoment}. LOAD: the {@link Place}. CALL: an operator,
	 * or a method of {@link Functions}.
	 */
	final Object what;
	final Term[] of;
	final boolean isTruth;
	/** By how many others, and for how many places. Only counted for what is needed in the end. */
	int uses;

	Term(int id, Kind kind, Object what, boolean isTruth, Term... of) {
		this.id = id;
		this.kind = kind;
		this.what = what;
		this.isTruth = isTruth;
		this.of = of.length == 0 ? NOTHING : of;
	}

	boolean isConstant() {
		return kind == Kind.CONSTANT;
	}

	boolean is(double value) {
		return kind == Kind.CONSTANT && (Double) what == value;
	}

	double value() {
		return (Double) what;
	}
}
