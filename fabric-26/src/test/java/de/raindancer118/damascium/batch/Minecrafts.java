package de.raindancer118.damascium.batch;

import com.mojang.blaze3d.vertex.MeshData;
import com.mojang.blaze3d.vertex.VertexSorting;
import java.nio.ByteBuffer;

/** Minecraft's own order. */
final class Minecrafts {
	private Minecrafts() {}

	/** Moves the buffer on behind the indices. */
	static void write(MeshData.SortState state, ByteBuffer to, VertexSorting sorting) {
		state.writeSortedIndexBuffer(to, sorting);
	}
}
