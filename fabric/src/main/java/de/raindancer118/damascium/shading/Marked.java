package de.raindancer118.damascium.shading;

import java.util.List;

/** A mesh or a vertex buffer that knows what its vertices belong to. */
public interface Marked {
	List<VertexMarks.Run> damascium$runs();

	void damascium$runs(List<VertexMarks.Run> runs);
}
