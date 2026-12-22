package de.raindancer118.damascium.shading;

import java.util.List;

/** A mesh or a vertex buffer that knows what its vertices belong to */
public interface Marked {
	List<Marks.Run> damascium$runs();

	void damascium$runs(List<Marks.Run> runs);
}
