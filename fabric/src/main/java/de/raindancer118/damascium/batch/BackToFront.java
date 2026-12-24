package de.raindancer118.damascium.batch;

import com.mojang.blaze3d.vertex.ByteBufferBuilder;
import com.mojang.blaze3d.vertex.MeshData;
import com.mojang.blaze3d.vertex.VertexFormat;
import com.mojang.blaze3d.vertex.VertexFormatElement;
import com.mojang.blaze3d.vertex.VertexSorting;
import de.raindancer118.damascium.ForeignMixins;
import de.raindancer118.damascium.mixin.batch.MeshDataAccessor;
import java.util.stream.Stream;
import org.joml.Vector3f;
import org.lwjgl.system.MemoryUtil;

/**
 * Puts quads into the order that Minecraft's own sort gives them, which is the only right one. Minecraft makes an object per quad and asks
 * another one for every comparison, this sorts plain numbers with {@link DepthSort}. Lemma 26 of docs/PROOF.md.
 */
public final class BackToFront {
	private static final boolean IS_UNCHANGED = Stream.of(MeshData.class, MeshData.SortState.class, VertexSorting.class)
			.noneMatch(ForeignMixins::isIn);
	private static final Vector3f ORIGIN = new Vector3f();

	private BackToFront() {}

	/**
	 * Only for the render thread.
	 *
	 * @param indices gets the indices of the sorted quads
	 * @return false if nothing happened and Minecraft has to sort
	 */
	public static boolean sort(MeshData mesh, ByteBufferBuilder indices, VertexSorting sorting) {
		var state = mesh.drawState();
		boolean isFlat = sorting == VertexSorting.ORTHOGRAPHIC_Z;
		if (!IS_UNCHANGED || state.mode() != VertexFormat.Mode.QUADS || state.format().getOffset(VertexFormatElement.POSITION) != 0
				|| !isFlat && sorting != VertexSorting.DISTANCE_TO_ORIGIN) {
			return false;
		}
		int count = state.vertexCount() / 4;
		// Before the indices get their place, because that may move the vertices
		rankQuads(MemoryUtil.memAddress(mesh.vertexBuffer()), state.format().getVertexSize(), count, isFlat);
		long to = indices.reserve(6 * count * state.indexType().bytes);
		DepthSort.write(count, to, state.indexType() == VertexFormat.IndexType.INT);
		((MeshDataAccessor) mesh).damascium$setIndices(indices.build());
		return true;
	}

	/** @param isFlat whether only the depth counts, and not the distance from the camera */
	private static void rankQuads(long vertices, int vertexSize, int count, boolean isFlat) {
		DepthSort.begin(count);
		for (int i = 0; i < count; i++) {
			long corner = vertices + 4L * vertexSize * i;
			long opposite = corner + 2L * vertexSize;
			float z = (MemoryUtil.memGetFloat(corner + 8) + MemoryUtil.memGetFloat(opposite + 8)) / 2;
			if (isFlat) {
				DepthSort.put(i, -z);
			} else {
				float x = (MemoryUtil.memGetFloat(corner) + MemoryUtil.memGetFloat(opposite)) / 2;
				float y = (MemoryUtil.memGetFloat(corner + 4) + MemoryUtil.memGetFloat(opposite + 4)) / 2;
				DepthSort.put(i, ORIGIN.distanceSquared(x, y, z));
			}
		}
	}
}
