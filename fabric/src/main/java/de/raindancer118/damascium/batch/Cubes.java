package de.raindancer118.damascium.batch;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import de.raindancer118.damascium.ForeignMixins;
import java.io.Serializable;
import java.util.List;
import net.minecraft.client.model.geom.ModelPart;
import org.lwjgl.opengl.GL15C;
import org.lwjgl.opengl.GL30C;
import org.lwjgl.opengl.GL43C;
import org.lwjgl.opengl.GL44C;
import org.lwjgl.opengl.GL45C;

/**
 * The cubes of one body part. They never change, so they stay on the graphics card, in one buffer for the parts of all models. Lemma 4 of
 * docs/PROOF.md.
 */
public final class Cubes {
	/** Only there to get the name of the method, which differs between the loaders. */
	private interface CompileMethod extends Serializable {
		void compile(ModelPart.Cube cube, PoseStack.Pose pose, VertexConsumer to, int light, int overlay, int color);
	}

	/** False if another mod bends the cubes or draws something else. */
	public static final boolean ARE_UNCHANGED = !ForeignMixins.isChanged(ModelPart.class, "damascium$draw")
			&& !ForeignMixins.isChanged(ModelPart.Cube.class, ForeignMixins.name((CompileMethod) ModelPart.Cube::compile));
	private static final int MIN_BUFFER_BYTES = 1 << 20;

	/** Has the quads of all parts, one part after the other. */
	private static int buffer;
	private static int bufferBytes;
	private static int usedBytes;
	/** Goes up when the models are loaded again. All parts then write their cubes anew. */
	private static int generation;

	final int firstQuad;
	/** 0 if the part needs Minecraft's own way, because another mod made something special of it. */
	final int quadCount;
	private final int cubeCount;
	private final int createdIn = generation;

	private Cubes(int firstQuad, int quadCount, int cubeCount) {
		this.firstQuad = firstQuad;
		this.quadCount = quadCount;
		this.cubeCount = cubeCount;
	}

	/** @param known what this returned for the part before, or null */
	public static Cubes of(Cubes known, List<ModelPart.Cube> cubes) {
		if (known != null && known.createdIn == generation && known.cubeCount == cubes.size()) {
			return known;
		}
		var quads = read(cubes);
		if (quads == null) {
			return new Cubes(0, 0, cubes.size());
		}
		int bytes = 4 * quads.length;
		if (buffer == 0 || usedBytes + bytes > bufferBytes) {
			grow(usedBytes + bytes);
		}
		GL45C.glNamedBufferSubData(buffer, usedBytes, quads);
		int firstQuad = usedBytes / (4 * VertexPulling.QUAD_INTS);
		usedBytes += bytes;
		return new Cubes(firstQuad, quads.length / VertexPulling.QUAD_INTS, cubes.size());
	}

	/** @return null for anything but plain cubes */
	static int[] read(List<ModelPart.Cube> cubes) {
		int count = 0;
		for (var cube : cubes) {
			if (cube.getClass() != ModelPart.Cube.class) {
				return null;
			}
			count += cube.polygons.length;
		}
		var quads = new int[count * VertexPulling.QUAD_INTS];
		int i = 0;
		for (var cube : cubes) {
			for (var polygon : cube.polygons) {
				int side = side(polygon.normal.x, polygon.normal.y, polygon.normal.z);
				if (polygon.vertices.length != 4 || side < 0) {
					return null;
				}
				for (var vertex : polygon.vertices) {
					quads[i++] = Float.floatToRawIntBits(vertex.pos.x() / 16.0F);
					quads[i++] = Float.floatToRawIntBits(vertex.pos.y() / 16.0F);
					quads[i++] = Float.floatToRawIntBits(vertex.pos.z() / 16.0F);
					quads[i++] = Float.floatToRawIntBits(vertex.u);
					quads[i++] = Float.floatToRawIntBits(vertex.v);
				}
				quads[i++] = side;
			}
		}
		return quads;
	}

	/** @return axis * 2, plus 1 for the negative direction, or -1 for a slanted one */
	private static int side(float x, float y, float z) {
		if (Math.abs(x) + Math.abs(y) + Math.abs(z) != 1) {
			return -1;
		}
		if (Math.abs(x) == 1) {
			return x < 0 ? 1 : 0;
		}
		if (Math.abs(y) == 1) {
			return y < 0 ? 3 : 2;
		}
		if (Math.abs(z) == 1) {
			return z < 0 ? 5 : 4;
		}
		return -1;
	}

	private static void grow(int neededBytes) {
		int nextBytes = Math.max(MIN_BUFFER_BYTES, Math.max(neededBytes, 2 * bufferBytes));
		int next = GL45C.glCreateBuffers();
		GL45C.glNamedBufferStorage(next, nextBytes, GL44C.GL_DYNAMIC_STORAGE_BIT);
		if (buffer != 0) {
			GL45C.glCopyNamedBufferSubData(buffer, next, 0, 0, usedBytes);
			GL15C.glDeleteBuffers(buffer);
		}
		buffer = next;
		bufferBytes = nextBytes;
	}

	static void bind(int binding) {
		GL30C.glBindBufferBase(GL43C.GL_SHADER_STORAGE_BUFFER, binding, buffer);
	}

	/** Has to be called before the models are replaced. */
	static void clear() {
		generation++;
		usedBytes = 0;
	}
}
