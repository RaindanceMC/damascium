package de.raindancer118.damascium.batch;

import com.mojang.blaze3d.vertex.MeshData;
import com.mojang.blaze3d.vertex.VertexSorting;
import com.mojang.renderpearl.api.pipeline.IndexType;
import java.nio.ByteBuffer;
import java.nio.ByteOrder;
import org.joml.Vector3f;
import org.lwjgl.system.MemoryUtil;

/**
 * Puts quads into the order that Minecraft's own sort gives them, which is the only right one. Minecraft asks an object for every
 * comparison, this sorts plain numbers with {@link DepthSort}. Lemma 26 of docs/PROOF.md.
 */
public final class BackToFront {
	private static final Vector3f ORIGIN = new Vector3f();
	private static final Vector3f POINT = new Vector3f();

	private BackToFront() {}

	/**
	 * Only on the render thread. Writes the indices where the buffer stands and moves it on behind them, as Minecraft does.
	 *
	 * @return whether it did. If not, Minecraft has to
	 */
	public static boolean sort(MeshData.SortState state, ByteBuffer to, VertexSorting sorting) {
		int bytes = bytes(state);
		// NoRisk hands over no centroids for what is opaque, and fills in the indices itself
		if (bytes == 0 || !knows(sorting) || to.remaining() < bytes || !to.isDirect() || to.order() != ByteOrder.nativeOrder()) {
			return false;
		}
		write(state, MemoryUtil.memAddress(to), sorting);
		to.position(to.position() + bytes);
		return true;
	}

	public static boolean knows(VertexSorting sorting) {
		return sorting == VertexSorting.ORTHOGRAPHIC_Z || sorting == VertexSorting.DISTANCE_TO_ORIGIN;
	}

	/** @return how much {@link #write} writes */
	public static int bytes(MeshData.SortState state) {
		return 6 * state.centroids().size() * state.indexType().bytes;
	}

	/** Only on the render thread, and only for what it {@link #knows}. */
	public static void write(MeshData.SortState state, long to, VertexSorting sorting) {
		boolean isFlat = sorting == VertexSorting.ORTHOGRAPHIC_Z;
		var points = state.centroids();
		int count = points.size();
		DepthSort.begin(count);
		for (int i = 0; i < count; i++) {
			// Not the numbers one by one: until 26.2 Minecraft had the height for the last of them
			var point = points.get(i, POINT);
			DepthSort.put(i, isFlat ? -point.z : ORIGIN.distanceSquared(point));
		}
		DepthSort.write(count, to, state.indexType() == IndexType.INT);
	}
}
