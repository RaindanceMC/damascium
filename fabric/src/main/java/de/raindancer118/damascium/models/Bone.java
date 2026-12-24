package de.raindancer118.damascium.models;

/** A part of a model that expressions can ask for or move: one of Minecraft's or one the pack brought. */
final class Bone {
	/** What packs call it, or null. */
	final String part;
	/** null for Minecraft's. */
	final Shape.Piece piece;
	/** Whether an expression mentions it. */
	boolean isUsed;
	/** Where the piece around it begins if that has no part of its own in the finished model. Expressions do not count it. */
	float x;
	float y;
	float z;

	Bone(String part, Shape.Piece piece) {
		this.part = part;
		this.piece = piece;
	}

	float offset(Channel channel) {
		return switch (channel) {
			case TX -> x;
			case TY -> y;
			case TZ -> z;
			default -> 0;
		};
	}

	@Override
	public String toString() {
		return part == null ? piece.id : part;
	}
}
