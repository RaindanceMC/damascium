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
 * Puts quads into the order that Minecraft's own sort gives them, which is the only right one: docs/PROOF.md, lemma 26. Minecraft
 * makes an object per quad and asks another one for every comparison.
 */
public final class BackToFront {
	private static final boolean IS_MINECRAFTS = Stream.of(MeshData.class, MeshData.SortState.class, VertexSorting.class)
			.noneMatch(ForeignMixins::isIn);
	private static final Vector3f ORIGIN = new Vector3f();

	private BackToFront() {}

	/**
	 * Only on the render thread.
	 *
	 * @param room where the indices go
	 * @return whether it did. If not, Minecraft has to
	 */
	public static boolean sort(MeshData mesh, ByteBufferBuilder room, VertexSorting sorting) {
		var state = mesh.drawState();
		boolean isFlat = sorting == VertexSorting.ORTHOGRAPHIC_Z;
		if (!IS_MINECRAFTS || state.mode() != VertexFormat.Mode.QUADS || state.format().getOffset(VertexFormatElement.POSITION) != 0
				|| !isFlat && sorting != VertexSorting.DISTANCE_TO_ORIGIN) {
			return false;
		}
		int count = state.vertexCount() / 4;
		rank(MemoryUtil.memAddress(mesh.vertexBuffer()), state.format().getVertexSize(), count, isFlat);
		// Moves the vertices if it has to grow
		long to = room.reserve(6 * count * state.indexType().bytes);
		DepthSort.write(count, to, state.indexType() == VertexFormat.IndexType.INT);
		((MeshDataAccessor) mesh).damascium$setIndices(room.build());
		return true;
	}

	private static void rank(long vertices, int size, int count, boolean isFlat) {
		DepthSort.begin(count);
		for (int i = 0; i < count; i++) {
			long near = vertices + 4L * size * i;
			long opposite = near + 2L * size;
			float z = (MemoryUtil.memGetFloat(near + 8) + MemoryUtil.memGetFloat(opposite + 8)) / 2;
			DepthSort.put(i,
					isFlat ? -z
							: ORIGIN.distanceSquared((MemoryUtil.memGetFloat(near) + MemoryUtil.memGetFloat(opposite)) / 2,
									(MemoryUtil.memGetFloat(near + 4) + MemoryUtil.memGetFloat(opposite + 4)) / 2, z));
		}
	}
}
