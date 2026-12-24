package de.raindancer118.damascium.models;

/**
 * Something with a value that outlives an expression: a variable, or a {@link Channel} of a part.
 *
 * @param name of a variable, null for a part
 * @param bone the part, null for a variable, and channel likewise
 */
record Place(Kind kind, String name, Bone bone, Channel channel, boolean isTruth) {
	enum Kind {
		/** What an entity remembers, var and varb. */
		MEMORY,
		/** What all of them share, global_var and global_varb. */
		SHARED,
		/** What is drawn around the entity, render. */
		AROUND,
		PART
	}

	static Place of(Kind kind, String name, boolean isTruth) {
		return new Place(kind, name, null, null, isTruth);
	}

	static Place of(Bone bone, Channel channel) {
		return new Place(Kind.PART, null, bone, channel, channel.isTruth());
	}
}
