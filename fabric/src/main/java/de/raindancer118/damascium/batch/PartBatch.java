package de.raindancer118.damascium.batch;

import com.mojang.blaze3d.platform.GlStateManager;
import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.blaze3d.vertex.BufferUploader;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import com.mojang.blaze3d.vertex.VertexFormat;
import com.mojang.blaze3d.vertex.VertexMultiConsumer;
import java.util.ArrayDeque;
import java.util.List;
import net.minecraft.client.Minecraft;
import net.minecraft.client.model.geom.ModelPart;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.SpriteCoordinateExpander;
import net.minecraft.client.renderer.texture.TextureAtlasSprite;
import net.minecraft.util.FastColor;
import net.minecraft.util.Mth;
import org.joml.Vector3f;
import org.lwjgl.opengl.GL11C;
import org.lwjgl.opengl.GL30C;
import org.lwjgl.opengl.GL43C;
import org.lwjgl.opengl.GL45C;
import org.lwjgl.system.MemoryUtil;

/**
 * Body parts that are drawn together with one render type. For each part the graphics card gets its pose and colour once and works out the
 * vertices itself with {@link VertexPulling}, instead of 36 bytes for every single vertex. The memory is reused from frame to frame. Lemma
 * 4 of docs/PROOF.md.
 */
public final class PartBatch {
	private static final int PART_BYTES = 4 * VertexPulling.PART_INTS;
	/** The number of the part and the number of the quad. */
	private static final int FACE_INTS = 2;
	private static final int FACE_BYTES = 4 * FACE_INTS;
	/** Every graphics card can bind buffers from multiples of this. */
	private static final int ALIGN_BYTES = 256;
	private static final int RING_BYTES = 4096 * ALIGN_BYTES;
	private static final ArrayDeque<PartBatch> UNUSED = new ArrayDeque<>();
	private static final Vector3f NORMAL = new Vector3f();
	private static RingBuffer ring;
	private static int vertexArray;

	private int partCapacity = 64;
	private int faceCapacity = 1024;
	/** Native memory with the parts and the faces, never given back. */
	private long parts = MemoryUtil.nmemAllocChecked((long) partCapacity * PART_BYTES);
	private long faces = MemoryUtil.nmemAllocChecked((long) faceCapacity * FACE_BYTES);
	private int partCount;
	private int faceCount;

	private PartBatch() {}

	/** @return an empty one. It has to be given back with {@link #release} or {@link #drawAndRelease}. */
	static PartBatch acquire() {
		var unused = UNUSED.poll();
		return unused == null ? new PartBatch() : unused;
	}

	/**
	 * Draws a body part in place of {@code ModelPart.compile}.
	 *
	 * @return false if Minecraft has to write its vertices
	 */
	public static boolean draw(VertexConsumer to, PoseStack.Pose pose, CubeHolder part, List<ModelPart.Cube> cubes, int light, int overlay,
			int color) {
		if (add(to, pose, part, light, overlay, color)) {
			return true;
		}
		// Enchanted things draw to two at once
		if (to instanceof VertexMultiConsumer.Double both && (takesParts(both.first) || takesParts(both.second))) {
			drawOrCompile(both.first, pose, part, cubes, light, overlay, color);
			drawOrCompile(both.second, pose, part, cubes, light, overlay, color);
			return true;
		}
		return false;
	}

	private static void drawOrCompile(VertexConsumer to, PoseStack.Pose pose, CubeHolder part, List<ModelPart.Cube> cubes, int light,
			int overlay, int color) {
		if (!draw(to, pose, part, cubes, light, overlay, color)) {
			for (var cube : cubes) {
				cube.compile(pose, to, light, overlay, color);
			}
		}
	}

	private static boolean takesParts(VertexConsumer to) {
		return to instanceof PartSink || to instanceof SpriteCoordinateExpander moved && moved.delegate instanceof PartSink;
	}

	private static boolean add(VertexConsumer to, PoseStack.Pose pose, CubeHolder part, int light, int overlay, int color) {
		if (to instanceof PartSink sink) {
			return sink.damascium$add(pose, part, light, overlay, color, null);
		}
		return to instanceof SpriteCoordinateExpander moved && moved.delegate instanceof PartSink sink
				&& sink.damascium$add(pose, part, light, overlay, color, moved.sprite);
	}

	/** @param sprite the texture within an atlas, or null if the part has a texture of its own */
	void add(PoseStack.Pose pose, Cubes cubes, int light, int overlay, int color, TextureAtlasSprite sprite) {
		reserve(1, cubes.quadCount);
		long to = parts + (long) partCount * PART_BYTES;
		writePose(pose, to);
		long rest = to + 4L * VertexPulling.POSE_INTS;
		MemoryUtil.memPutInt(rest, FastColor.ABGR32.fromArgb32(color));
		MemoryUtil.memPutInt(rest + 4, overlay);
		MemoryUtil.memPutInt(rest + 8, light);
		MemoryUtil.memPutFloat(rest + 12, sprite == null ? 0 : sprite.getU0());
		MemoryUtil.memPutFloat(rest + 16, sprite == null ? 0 : sprite.getV0());
		MemoryUtil.memPutFloat(rest + 20, sprite == null ? 1 : sprite.getU1() - sprite.getU0());
		MemoryUtil.memPutFloat(rest + 24, sprite == null ? 1 : sprite.getV1() - sprite.getV0());
		long face = faces + (long) faceCount * FACE_BYTES;
		for (int i = 0; i < cubes.quadCount; i++, face += FACE_BYTES) {
			MemoryUtil.memPutInt(face, partCount);
			MemoryUtil.memPutInt(face + 4, cubes.firstQuad + i);
		}
		partCount++;
		faceCount += cubes.quadCount;
	}

	/** Adds what {@link #copyParts} and {@link #copyFaces} returned, moved to another place. */
	public void add(int[] moreParts, int[] moreFaces, float x, float y, float z) {
		int addedParts = moreParts.length / VertexPulling.PART_INTS;
		int addedFaces = moreFaces.length / FACE_INTS;
		reserve(addedParts, addedFaces);
		long to = parts + (long) partCount * PART_BYTES;
		MemoryUtil.memIntBuffer(to, moreParts.length).put(moreParts);
		// The last number in each of the three rows of the pose
		for (int i = 0; i < addedParts; i++, to += PART_BYTES) {
			MemoryUtil.memPutFloat(to + 12, MemoryUtil.memGetFloat(to + 12) + x);
			MemoryUtil.memPutFloat(to + 28, MemoryUtil.memGetFloat(to + 28) + y);
			MemoryUtil.memPutFloat(to + 44, MemoryUtil.memGetFloat(to + 44) + z);
		}
		long face = faces + (long) faceCount * FACE_BYTES;
		for (int i = 0; i < moreFaces.length; i += FACE_INTS, face += FACE_BYTES) {
			MemoryUtil.memPutInt(face, partCount + moreFaces[i]);
			MemoryUtil.memPutInt(face + 4, moreFaces[i + 1]);
		}
		partCount += addedParts;
		faceCount += addedFaces;
	}

	private void reserve(int moreParts, int moreFaces) {
		if (partCount + moreParts > partCapacity) {
			partCapacity = Math.max(2 * partCapacity, partCount + moreParts);
			parts = MemoryUtil.nmemReallocChecked(parts, (long) partCapacity * PART_BYTES);
		}
		if (faceCount + moreFaces > faceCapacity) {
			faceCapacity = Math.max(2 * faceCapacity, faceCount + moreFaces);
			faces = MemoryUtil.nmemReallocChecked(faces, (long) faceCapacity * FACE_BYTES);
		}
	}

	int[] copyParts() {
		return toArray(parts, partCount * VertexPulling.PART_INTS);
	}

	int[] copyFaces() {
		return toArray(faces, faceCount * FACE_INTS);
	}

	static int[] toArray(long address, int length) {
		var array = new int[length];
		MemoryUtil.memIntBuffer(address, length).get(array);
		return array;
	}

	/** Writes everything that follows from the pose, {@link VertexPulling#POSE_INTS} numbers. */
	static void writePose(PoseStack.Pose pose, long to) {
		var matrix = pose.pose();
		MemoryUtil.memPutFloat(to, matrix.m00());
		MemoryUtil.memPutFloat(to + 4, matrix.m10());
		MemoryUtil.memPutFloat(to + 8, matrix.m20());
		MemoryUtil.memPutFloat(to + 12, matrix.m30());
		MemoryUtil.memPutFloat(to + 16, matrix.m01());
		MemoryUtil.memPutFloat(to + 20, matrix.m11());
		MemoryUtil.memPutFloat(to + 24, matrix.m21());
		MemoryUtil.memPutFloat(to + 28, matrix.m31());
		MemoryUtil.memPutFloat(to + 32, matrix.m02());
		MemoryUtil.memPutFloat(to + 36, matrix.m12());
		MemoryUtil.memPutFloat(to + 40, matrix.m22());
		MemoryUtil.memPutFloat(to + 44, matrix.m32());
		MemoryUtil.memPutInt(to + 48, packNormal(pose.transformNormal(1, 0, 0, NORMAL)));
		MemoryUtil.memPutInt(to + 52, packNormal(pose.transformNormal(0, 1, 0, NORMAL)));
		MemoryUtil.memPutInt(to + 56, packNormal(pose.transformNormal(0, 0, 1, NORMAL)));
	}

	/** Rounds towards zero like Minecraft, so the opposite side is exactly the negative. */
	static int packNormal(Vector3f normal) {
		return packNormal(normal.x) | packNormal(normal.y) << 8 | packNormal(normal.z) << 16;
	}

	private static int packNormal(float length) {
		return (int) (Mth.clamp(length, -1.0F, 1.0F) * 127.0F) & 0xFF;
	}

	void drawAndRelease(RenderType type) {
		try {
			if (faceCount > 0) {
				draw(type);
			}
		} finally {
			release();
		}
	}

	/** Empties it, for the next one who calls {@link #acquire}. */
	void release() {
		partCount = 0;
		faceCount = 0;
		UNUSED.add(this);
	}

	private void draw(RenderType type) {
		type.setupRenderState();
		var shader = PartShaders.copyOf(RenderSystem.getShader());
		if (vertexArray == 0) {
			vertexArray = GL45C.glCreateVertexArrays();
			ring = new RingBuffer(RING_BYTES);
		}
		int partBytes = partCount * PART_BYTES;
		int faceBytes = faceCount * FACE_BYTES;
		int faceOffset = (partBytes + ALIGN_BYTES - 1) / ALIGN_BYTES * ALIGN_BYTES;
		int offset = ring.take(faceOffset + faceBytes, ALIGN_BYTES);
		MemoryUtil.memCopy(parts, ring.address(offset), partBytes);
		MemoryUtil.memCopy(faces, ring.address(offset + faceOffset), faceBytes);
		GlStateManager._glBindVertexArray(vertexArray);
		int indexCount = 6 * faceCount;
		var indices = RenderSystem.getSequentialBuffer(VertexFormat.Mode.QUADS);
		indices.bind(indexCount);
		shader.setDefaultUniforms(VertexFormat.Mode.QUADS, RenderSystem.getModelViewMatrix(), RenderSystem.getProjectionMatrix(),
				Minecraft.getInstance().getWindow());
		shader.apply();
		// The bindings of the buffers in VertexPulling
		Cubes.bind(0);
		GL30C.glBindBufferRange(GL43C.GL_SHADER_STORAGE_BUFFER, 1, ring.id(), offset, partBytes);
		GL30C.glBindBufferRange(GL43C.GL_SHADER_STORAGE_BUFFER, 2, ring.id(), offset + faceOffset, faceBytes);
		RenderSystem.drawElements(GL11C.GL_TRIANGLES, indexCount, indices.type().asGLType);
		shader.clear();
		type.clearRenderState();
		BufferUploader.invalidate();
	}
}
