package de.raindancer118.damascium.engine;

import de.raindancer118.damascium.engine.GlState;
import org.joml.Vector4f;
import org.lwjgl.opengl.GL11C;
import org.lwjgl.opengl.GL13C;
import org.lwjgl.opengl.GL33C;
import org.lwjgl.opengl.GL45C;

/** Says the colors of a finished picture in the numbers of another monitor, for shader packs. */
public final class Recolor {
	private static int corners;

	private Recolor() {}

	/**
	 * @param picture the texture that is also being drawn into
	 * @param rows of the matrix that turns light into the colors of the monitor
	 * @param curve see recolor.fsh
	 */
	public static void apply(int picture, Vector4f[] rows, float curve) {
		if (corners == 0) {
			corners = GlState._glGenVertexArrays();
		}
		var program = Program.draw("recolor");
		GlState._disableDepthTest();
		GlState._disableCull();
		GlState._disableBlend(0);
		GlState._activeTexture(GL13C.GL_TEXTURE0);
		GlState._bindTexture(picture);
		GL33C.glBindSampler(0, 0);
		program.use();
		program.set("Picture", 0);
		program.set("Rows", rows);
		program.set("Curve", curve);
		GL45C.glTextureBarrier();
		GlState._glBindVertexArray(corners);
		GL11C.glDrawArrays(GL11C.GL_TRIANGLES, 0, 3);
		GlState._glBindVertexArray(0);
		GlState._glUseProgram(0);
	}
}
