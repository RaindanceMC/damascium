package de.raindancer118.damascium.lod;

import net.irisshaders.iris.compat.dh.IrisLodRenderProgram;
import org.joml.Matrix4fc;

/** What we know about, and add to, a pack's LOD program. */
public interface SplitProgram {
	/**
	 * @param geometry records the faces, null if the pack's shader could not be split
	 * @param fading like geometry, for sections the pack fades out, null if geometry is
	 * @param light runs the pack's lighting on the record, null if geometry is
	 * @param hiddenUntil see {@link ShaderSplit}
	 * @param solidFrom see {@link ShaderSplit}
	 * @param waits see {@link ShaderSplit}
	 */
	record Parts(boolean keepsPositions, IrisLodRenderProgram geometry, IrisLodRenderProgram fading, IrisLodRenderProgram light, float hiddenUntil, float solidFrom, boolean waits) {
	}

	record Uniforms(Matrix4fc projection, Matrix4fc modelView, int worldYOffset, float partialTicks) {
	}

	Parts damascium$parts();

	void damascium$parts(Parts parts);

	/** The last values Iris filled in. */
	Uniforms damascium$uniforms();

	int damascium$id();
}
