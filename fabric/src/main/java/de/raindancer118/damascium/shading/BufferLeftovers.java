package de.raindancer118.damascium.shading;

import de.raindancer118.damascium.shaders.Blend;
import de.raindancer118.damascium.shaders.Program;
import de.raindancer118.damascium.shaders.Shader;
import de.raindancer118.damascium.shaders.Stage;
import java.util.regex.Pattern;

/**
 * Finds out in which textures of the color buffers somebody can still see what was in there before the picture began. It has to be told
 * everything that reads and draws, in the order of the picture. See docs/proof/shading.md, 8.
 */
final class BufferLeftovers {
	/** What {@link Inputs#screen} makes of "gl_Position = ftransform();". */
	private static final String WHOLE_SCREEN = "(((mat4(2, 0, 0, 0, 0, 2, 0, 0, 0, 0, 0, 0, -1, -1, 0, 1)) * (mat4(1))) * (vec4(iris_corner, 0, 1)))";
	private static final Pattern POSITION = Pattern.compile("void main\\(\\)\\s*\\{([^{}]*?)gl_Position = ([^;]*);");
	private static final Pattern BRANCH = Pattern.compile("\\b(if|else|for|while|do|switch|return)\\b");
	final UnusedMipmaps mipmaps;
	// Both by texture and buffer, 1 stands for the second textures
	/** Whether somebody saw what was in there before the picture. */
	private final boolean[][] seen;
	/** Whether nothing of that is left. */
	private final boolean[][] covered;

	BufferLeftovers(int buffers) {
		seen = new boolean[2][buffers];
		covered = new boolean[2][buffers];
		mipmaps = new UnusedMipmaps(buffers);
	}

	void read(int buffer, boolean second) {
		int side = second ? 1 : 0;
		seen[side][buffer] |= !covered[side][buffer];
	}

	/** @param buffers one bit for each */
	void read(int buffers, boolean[] second) {
		for (int left = buffers; left != 0; left &= left - 1) {
			int buffer = Integer.numberOfTrailingZeros(left);
			read(buffer, second[buffer]);
		}
	}

	/** @param second by buffer, which of the two textures it reads */
	void read(PipelinePrograms.Handle handle, boolean[] second) {
		read(handle.linked.allColors(), second);
		mipmaps.read(handle.shader, second);
	}

	/** @param covers whether nothing of what was there is left */
	void draw(int[] buffers, boolean[] second, boolean covers) {
		for (int buffer : buffers) {
			if (covers) {
				covered[second[buffer] ? 1 : 0][buffer] = true;
			} else {
				read(buffer, second[buffer]);
			}
		}
	}

	/** Whether anybody sees what was in the texture before the picture. */
	boolean areSeen(int buffer, boolean second) {
		return seen[second ? 1 : 0][buffer];
	}

	/**
	 * For a buffer that is kept and ends in its second texture: whether the two can swap their roles instead of copying the second into the
	 * first. The copy looks at the second texture as well, which matters if the pack has swapped them without drawing.
	 */
	boolean canSwap(int buffer) {
		read(buffer, true);
		return !areSeen(buffer, true);
	}

	/** Whether a program for the whole screen certainly writes every pixel, no matter what its uniforms say. When in doubt it does not. */
	static boolean covers(Program program, Shader shader) {
		if (shader.sources.containsKey(Stage.GEOMETRY) || shader.outputs.size() != program.drawBuffers.length) {
			return false;
		}
		var view = program.viewport;
		boolean isWhole = view.scale() == 1 && view.x() == 0 && view.y() == 0;
		boolean isOpaque = (program.blend == null || program.blend.equals(Blend.OFF)) && program.bufferBlends.isEmpty();
		return isWhole && isOpaque && !shader.sources.get(Stage.FRAGMENT).contains("discard")
				&& isWholeScreen(shader.sources.get(Stage.VERTEX));
	}

	/** Whether a vertex shader certainly puts its corners into those of the screen. */
	private static boolean isWholeScreen(String vertex) {
		var position = POSITION.matcher(vertex);
		return position.find() && position.group(2).equals(WHOLE_SCREEN) && !BRANCH.matcher(position.group(1)).find()
				&& vertex.indexOf("gl_Position") == vertex.lastIndexOf("gl_Position");
	}
}
