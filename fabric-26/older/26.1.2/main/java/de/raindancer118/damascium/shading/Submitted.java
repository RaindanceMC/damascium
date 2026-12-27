package de.raindancer118.damascium.shading;

/** What belongs to whom between the moment when Minecraft notes something down and the one when it is drawn. */
public final class Submitted {
	private Submitted() {}

	/** @return who is being noted down, null without a pack */
	public static VertexMarks.Run now() {
		return Frame.isDrawing() ? VertexMarks.now(0) : null;
	}

	/** What is written from now on belongs to this one. */
	public static void goOn(VertexMarks.Run owner) {
		if (owner != null && Frame.isDrawing()) {
			VertexMarks.entity(owner.entity());
			VertexMarks.blockEntity(owner.blockEntity());
			VertexMarks.item(owner.item());
			VertexMarks.stage(owner.stage());
		}
	}
}
