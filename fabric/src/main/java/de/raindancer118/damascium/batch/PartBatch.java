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
 * Body parts to draw with one render type. For each the graphics card gets its pose and looks once and works out the
 * vertices itself, instead of 36 bytes for every single vertex.
 */
public final class PartBatch {
	private static final int PART_BYTES = 4 * VertexPulling.PART_INTS;
	private static final int FACE_BYTES = 8;
	/** Every graphics card can bind buffers from multiples of this. */
	private static final int ALIGN = 256;
	private static final ArrayDeque<PartBatch> UNUSED = new ArrayDeque<>();
	private static final Vector3f NORMAL = new Vector3f();
	private static RingBuffer ring;
	private static int vertexArray;

	private int partRoom = 64;
	private int faceRoom = 1024;
	private long parts = MemoryUtil.nmemAllocChecked((long) partRoom * PART_BYTES);
	private long faces = MemoryUtil.nmemAllocChecked((long) faceRoom * FACE_BYTES);
	private int partCount;
	private int faceCount;

	private PartBatch() {}

	static PartBatch take() {
		var parts = UNUSED.poll();
		return parts == null ? new PartBatch() : parts;
	}

	/**
	 * Draws a body part.
	 *
	 * @return false if Minecraft has to write its vertices
	 */
	public static boolean draw(VertexConsumer to, PoseStack.Pose pose, CubeHolder part, List<ModelPart.Cube> cubes, int light, int overlay,
			int color) {
		if (add(to, pose, part, light, overlay, color)) {
			return true;
		}
		// Enchanted things draw to two at once
		if (to instanceof VertexMultiConsumer.Double both && (wants(both.first) || wants(both.second))) {
			each(both.first, pose, part, cubes, light, overlay, color);
			each(both.second, pose, part, cubes, light, overlay, color);
			return true;
		}
		return false;
	}

	private static void each(VertexConsumer to, PoseStack.Pose pose, CubeHolder part, List<ModelPart.Cube> cubes, int light, int overlay,
			int color) {
		if (!draw(to, pose, part, cubes, light, overlay, color)) {
			for (var cube : cubes) {
				cube.compile(pose, to, light, overlay, color);
			}
		}
	}

	private static boolean wants(VertexConsumer to) {
		return to instanceof PartSink || to instanceof SpriteCoordinateExpander moved && moved.delegate instanceof PartSink;
	}

	private static boolean add(VertexConsumer to, PoseStack.Pose pose, CubeHolder part, int light, int overlay, int color) {
		if (to instanceof PartSink sink) {
			return sink.damascium$add(pose, part, light, overlay, color, null);
		}
		return to instanceof SpriteCoordinateExpander moved && moved.delegate instanceof PartSink sink
				&& sink.damascium$add(pose, part, light, overlay, color, moved.sprite);
	}

	private void reserve(int moreParts, int moreFaces) {
		if (partCount + moreParts > partRoom) {
			partRoom = Math.max(2 * partRoom, partCount + moreParts);
			parts = MemoryUtil.nmemReallocChecked(parts, (long) partRoom * PART_BYTES);
		}
		if (faceCount + moreFaces > faceRoom) {
			faceRoom = Math.max(2 * faceRoom, faceCount + moreFaces);
			faces = MemoryUtil.nmemReallocChecked(faces, (long) faceRoom * FACE_BYTES);
		}
	}

	/** Adds what {@link #copyParts} and {@link #copyFaces} returned, moved to another place. */
	public void add(int[] moreParts, int[] moreFaces, float x, float y, float z) {
		int partsMore = moreParts.length / VertexPulling.PART_INTS;
		int facesMore = moreFaces.length / 2;
		reserve(partsMore, facesMore);
		long to = parts + (long) partCount * PART_BYTES;
		MemoryUtil.memIntBuffer(to, moreParts.length).put(moreParts);
		for (int i = 0; i < partsMore; i++, to += PART_BYTES) {
			MemoryUtil.memPutFloat(to + 12, MemoryUtil.memGetFloat(to + 12) + x);
			MemoryUtil.memPutFloat(to + 28, MemoryUtil.memGetFloat(to + 28) + y);
			MemoryUtil.memPutFloat(to + 44, MemoryUtil.memGetFloat(to + 44) + z);
		}
		long face = faces + (long) faceCount * FACE_BYTES;
		for (int i = 0; i < moreFaces.length; i += 2, face += FACE_BYTES) {
			MemoryUtil.memPutInt(face, partCount + moreFaces[i]);
			MemoryUtil.memPutInt(face + 4, moreFaces[i + 1]);
		}
		partCount += partsMore;
		faceCount += facesMore;
	}

	int[] copyParts() {
		return copy(parts, partCount * VertexPulling.PART_INTS);
	}

	int[] copyFaces() {
		return copy(faces, faceCount * 2);
	}

	static int[] copy(long from, int length) {
		int[] all = new int[length];
		MemoryUtil.memIntBuffer(from, length).get(all);
		return all;
	}

	void add(PoseStack.Pose pose, Cubes cubes, int light, int overlay, int color, TextureAtlasSprite sprite) {
		reserve(1, cubes.count);
		long to = parts + (long) partCount * PART_BYTES;
		write(pose, to);
		MemoryUtil.memPutInt(to + 60, FastColor.ABGR32.fromArgb32(color));
		MemoryUtil.memPutInt(to + 64, overlay);
		MemoryUtil.memPutInt(to + 68, light);
		MemoryUtil.memPutFloat(to + 72, sprite == null ? 0 : sprite.getU0());
		MemoryUtil.memPutFloat(to + 76, sprite == null ? 0 : sprite.getV0());
		MemoryUtil.memPutFloat(to + 80, sprite == null ? 1 : sprite.getU1() - sprite.getU0());
		MemoryUtil.memPutFloat(to + 84, sprite == null ? 1 : sprite.getV1() - sprite.getV0());
		long face = faces + (long) faceCount * FACE_BYTES;
		for (int i = 0; i < cubes.count; i++, face += FACE_BYTES) {
			MemoryUtil.memPutInt(face, partCount);
			MemoryUtil.memPutInt(face + 4, cubes.first + i);
		}
		partCount++;
		faceCount += cubes.count;
	}

	/** Everything that follows from the pose, {@link VertexPulling#POSE_INTS} numbers. */
	static void write(PoseStack.Pose pose, long to) {
		var place = pose.pose();
		MemoryUtil.memPutFloat(to, place.m00());
		MemoryUtil.memPutFloat(to + 4, place.m10());
		MemoryUtil.memPutFloat(to + 8, place.m20());
		MemoryUtil.memPutFloat(to + 12, place.m30());
		MemoryUtil.memPutFloat(to + 16, place.m01());
		MemoryUtil.memPutFloat(to + 20, place.m11());
		MemoryUtil.memPutFloat(to + 24, place.m21());
		MemoryUtil.memPutFloat(to + 28, place.m31());
		MemoryUtil.memPutFloat(to + 32, place.m02());
		MemoryUtil.memPutFloat(to + 36, place.m12());
		MemoryUtil.memPutFloat(to + 40, place.m22());
		MemoryUtil.memPutFloat(to + 44, place.m32());
		MemoryUtil.memPutInt(to + 48, packed(pose.transformNormal(1, 0, 0, NORMAL)));
		MemoryUtil.memPutInt(to + 52, packed(pose.transformNormal(0, 1, 0, NORMAL)));
		MemoryUtil.memPutInt(to + 56, packed(pose.transformNormal(0, 0, 1, NORMAL)));
	}

	/** Rounded towards zero like Minecraft does it, so the opposite side is exactly the negative. */
	static int packed(Vector3f normal) {
		return packed(normal.x) | packed(normal.y) << 8 | packed(normal.z) << 16;
	}

	private static int packed(float length) {
		return (int) (Mth.clamp(length, -1.0F, 1.0F) * 127.0F) & 0xFF;
	}

	/** Draws everything and gives this back. */
	void finish(RenderType type) {
		try {
			if (faceCount > 0) {
				draw(type);
			}
		} finally {
			putBack();
		}
	}

	void putBack() {
		partCount = 0;
		faceCount = 0;
		UNUSED.add(this);
	}

	private void draw(RenderType type) {
		type.setupRenderState();
		var shader = PartShaders.of(RenderSystem.getShader());
		if (vertexArray == 0) {
			vertexArray = GL45C.glCreateVertexArrays();
			ring = new RingBuffer(4096 * ALIGN);
		}
		int partBytes = partCount * PART_BYTES;
		int faceBytes = faceCount * FACE_BYTES;
		int facesAt = (partBytes + ALIGN - 1) / ALIGN * ALIGN;
		int at = ring.take(facesAt + faceBytes, ALIGN);
		MemoryUtil.memCopy(parts, ring.address(at), partBytes);
		MemoryUtil.memCopy(faces, ring.address(at + facesAt), faceBytes);
		GlStateManager._glBindVertexArray(vertexArray);
		int indices = 6 * faceCount;
		var order = RenderSystem.getSequentialBuffer(VertexFormat.Mode.QUADS);
		order.bind(indices);
		shader.setDefaultUniforms(VertexFormat.Mode.QUADS, RenderSystem.getModelViewMatrix(), RenderSystem.getProjectionMatrix(),
				Minecraft.getInstance().getWindow());
		shader.apply();
		Cubes.bind(0);
		GL30C.glBindBufferRange(GL43C.GL_SHADER_STORAGE_BUFFER, 1, ring.id(), at, partBytes);
		GL30C.glBindBufferRange(GL43C.GL_SHADER_STORAGE_BUFFER, 2, ring.id(), at + facesAt, faceBytes);
		RenderSystem.drawElements(GL11C.GL_TRIANGLES, indices, order.type().asGLType);
		shader.clear();
		type.clearRenderState();
		BufferUploader.invalidate();
	}
}
