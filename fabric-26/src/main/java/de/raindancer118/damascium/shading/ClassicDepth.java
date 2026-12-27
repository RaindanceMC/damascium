package de.raindancer118.damascium.shading;

import static org.lwjgl.opengl.GL45C.*;

import org.joml.Matrix4f;

/**
 * Packs count depth the way OpenGL always did: 0 is near, 1 is far, and before that the range goes from -1 to 1. Since 26.2 Minecraft
 * counts from 1 down to 0, in both places. While a pack draws, the depth of the picture is one that packs know.
 */
public final class ClassicDepth {
	private enum Mode {
		/** Everything is as Minecraft wants it. */
		MINECRAFTS,
		CLASSIC,
		/** Programs that count like Minecraft leave classic depth behind. */
		TURNED
	}

	private static final Matrix4f TO_CLASSIC = new Matrix4f().m22(-2).m32(1);
	private static final Matrix4f FROM_CLASSIC = new Matrix4f().m22(-0.5F).m32(0.5F);
	private static Mode mode = Mode.MINECRAFTS;

	private ClassicDepth() {}

	/** What comes next is drawn by the programs of a pack, or by others that think like them. */
	public static void on() {
		set(Mode.CLASSIC);
	}

	/** What comes next is drawn into the picture of a pack, but by a program of Minecraft. */
	static void turned() {
		set(Mode.TURNED);
	}

	/** What comes next has nothing to do with a pack. */
	static void off() {
		set(Mode.MINECRAFTS);
	}

	private static void set(Mode next) {
		if (mode == next) {
			return;
		}
		mode = next;
		glClipControl(GL_LOWER_LEFT, next == Mode.CLASSIC ? GL_NEGATIVE_ONE_TO_ONE : GL_ZERO_TO_ONE);
		glDepthRange(next == Mode.TURNED ? 1 : 0, next == Mode.TURNED ? 0 : 1);
	}

	/** @return the same projection the way packs count */
	static Matrix4f classic(Matrix4f projection) {
		return TO_CLASSIC.mul(projection, new Matrix4f());
	}

	/** Undoes {@link #classic}. */
	static Matrix4f minecrafts(Matrix4f projection) {
		return FROM_CLASSIC.mul(projection, new Matrix4f());
	}

	/** @return the comparison that finds out the same about classic depth */
	static int turned(int comparison) {
		return switch (comparison) {
			case GL_LESS -> GL_GREATER;
			case GL_LEQUAL -> GL_GEQUAL;
			case GL_GREATER -> GL_LESS;
			case GL_GEQUAL -> GL_LEQUAL;
			default -> comparison;
		};
	}
}
