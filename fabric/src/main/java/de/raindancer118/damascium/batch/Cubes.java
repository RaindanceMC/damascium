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

/** The cubes of one body part. They never change, so they stay on the graphics card. */
public final class Cubes {
	private interface Drawing extends Serializable {
		void draw(ModelPart.Cube cube, PoseStack.Pose pose, VertexConsumer to, int light, int overlay, int color);
	}

	/** Not if another mod bends them or draws something else. See docs/PROOF.md, lemma 4 */
	public static final boolean ARE_MINECRAFTS = !ForeignMixins.isChanged(ModelPart.class, "damascium$draw")
			&& !ForeignMixins.isChanged(ModelPart.Cube.class, ForeignMixins.name((Drawing) ModelPart.Cube::compile));
	private static final int START_BYTES = 1 << 20;

	/** Where the quads of all parts lie. Starts over when the models are loaded again. */
	private static int buffer;
	private static int size;
	private static int used;
	private static int generation;

	final int first;
	/** 0 if they need Minecraft's own way, because another mod made something special of them. */
	final int count;
	private final int cubes;
	private final int madeIn = generation;

	private Cubes(int first, int count, int cubes) {
		this.first = first;
		this.count = count;
		this.cubes = cubes;
	}

	/** @param known what this returned for the part before, or null */
	public static Cubes of(Cubes known, List<ModelPart.Cube> cubes) {
		if (known != null && known.madeIn == generation && known.cubes == cubes.size()) {
			return known;
		}
		int[] quads = read(cubes);
		if (quads == null) {
			return new Cubes(0, 0, cubes.size());
		}
		int bytes = 4 * quads.length;
		if (buffer == 0 || used + bytes > size) {
			grow(used + bytes);
		}
		GL45C.glNamedBufferSubData(buffer, used, quads);
		int first = used / (4 * VertexPulling.QUAD_INTS);
		used += bytes;
		return new Cubes(first, quads.length / VertexPulling.QUAD_INTS, cubes.size());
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
		int[] quads = new int[count * VertexPulling.QUAD_INTS];
		int at = 0;
		for (var cube : cubes) {
			for (var polygon : cube.polygons) {
				int side = side(polygon.normal.x, polygon.normal.y, polygon.normal.z);
				if (polygon.vertices.length != 4 || side < 0) {
					return null;
				}
				for (var vertex : polygon.vertices) {
					quads[at++] = Float.floatToRawIntBits(vertex.pos.x() / 16.0F);
					quads[at++] = Float.floatToRawIntBits(vertex.pos.y() / 16.0F);
					quads[at++] = Float.floatToRawIntBits(vertex.pos.z() / 16.0F);
					quads[at++] = Float.floatToRawIntBits(vertex.u);
					quads[at++] = Float.floatToRawIntBits(vertex.v);
				}
				quads[at++] = side;
			}
		}
		return quads;
	}

	/** @return axis * 2, plus 1 for the negative direction, or -1 for a slanted one */
	private static int side(float x, float y, float z) {
		int axis = x != 0 ? 0 : y != 0 ? 1 : 2;
		float length = axis == 0 ? x : axis == 1 ? y : z;
		return Math.abs(x) + Math.abs(y) + Math.abs(z) == 1 && Math.abs(length) == 1 ? axis * 2 + (length < 0 ? 1 : 0) : -1;
	}

	private static void grow(int needed) {
		int bigger = Math.max(START_BYTES, Math.max(needed, 2 * size));
		int next = GL45C.glCreateBuffers();
		GL45C.glNamedBufferStorage(next, bigger, GL44C.GL_DYNAMIC_STORAGE_BIT);
		if (buffer != 0) {
			GL45C.glCopyNamedBufferSubData(buffer, next, 0, 0, used);
			GL15C.glDeleteBuffers(buffer);
		}
		buffer = next;
		size = bigger;
	}

	static void bind(int binding) {
		GL30C.glBindBufferBase(GL43C.GL_SHADER_STORAGE_BUFFER, binding, buffer);
	}

	/** The models are about to be replaced. */
	static void forget() {
		generation++;
		used = 0;
	}
}
