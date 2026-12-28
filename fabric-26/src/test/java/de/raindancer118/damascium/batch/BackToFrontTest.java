package de.raindancer118.damascium.batch;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.mojang.blaze3d.vertex.CompactVectorArray;
import com.mojang.blaze3d.vertex.MeshData;
import com.mojang.blaze3d.vertex.VertexSorting;
import com.mojang.renderpearl.api.pipeline.IndexType;
import java.nio.ByteBuffer;
import java.nio.ByteOrder;
import java.util.Random;
import java.util.function.Function;
import org.joml.Vector3f;
import org.junit.jupiter.api.Test;

/** Lemma 26. */
class BackToFrontTest {
	private static final float[] ODD = {0, -0f, Float.NaN, Float.POSITIVE_INFINITY, Float.NEGATIVE_INFINITY, Float.MIN_VALUE,
		-Float.MIN_VALUE, Float.MAX_VALUE, -Float.MAX_VALUE, 1, -1};

	private interface Corner {
		float next();
	}

	private static MeshData.SortState state(int quads, Function<Random, Corner> kind, IndexType type) {
		var corner = kind.apply(new Random(31L * quads));
		var points = new CompactVectorArray(quads);
		for (int i = 0; i < quads; i++) {
			points.set(i, corner.next(), corner.next(), corner.next());
		}
		return new MeshData.SortState(points, type);
	}

	/** With something in front of the indices and behind them, as in the buffer that all meshes share. */
	private static ByteBuffer room(int quads, IndexType type) {
		return ByteBuffer.allocateDirect(6 * quads * type.bytes + 24).order(ByteOrder.nativeOrder()).position(16);
	}

	private static void compare(int quads, Function<Random, Corner> kind) {
		for (var sorting : new VertexSorting[] {VertexSorting.DISTANCE_TO_ORIGIN, VertexSorting.ORTHOGRAPHIC_Z}) {
			for (var type : IndexType.values()) {
				if (type == IndexType.SHORT && 4 * quads > 65_536) {
					continue;
				}
				var state = state(quads, kind, type);
				var minecrafts = room(quads, type);
				Minecrafts.write(state, minecrafts, sorting);
				var ours = room(quads, type);
				assertTrue(BackToFront.sort(state, ours, sorting));
				assertEquals(minecrafts.position(), ours.position());
				assertEquals(minecrafts.clear(), ours.clear(), quads + " quads");
			}
		}
	}

	@Test
	void findsMinecraftsOrder() {
		for (int quads : new int[] {1, 2, 3, 44, 45, 191, 192, 193, 1000, 5000, 16383, 16384, 40000}) {
			compare(quads, random -> () -> random.nextFloat(-64, 64));
			compare(quads, random -> () -> random.nextInt(3));
			compare(quads, random -> () -> 7);
		}
	}

	@Test
	void oddDistancesGoWhereMinecraftPutsThem() {
		for (int quads : new int[] {60, 900, 17000}) {
			compare(quads, random -> () -> ODD[random.nextInt(ODD.length)]);
			compare(quads, random -> () -> Float.intBitsToFloat(random.nextInt()));
		}
	}

	@Test
	void ranksFollowFloatCompare() {
		var random = new Random(26);
		for (int i = 0; i < 1_000_000; i++) {
			float one = i < 121 ? ODD[i % 11] : Float.intBitsToFloat(random.nextInt());
			float other = i < 121 ? ODD[i / 11] : random.nextInt(4) == 0 ? Math.nextUp(one) : Float.intBitsToFloat(random.nextInt());
			assertEquals(Integer.signum(Float.compare(other, one)), Integer.compare(DepthSort.rankOf(one), DepthSort.rankOf(other)),
					one + " and " + other);
		}
	}

	@Test
	void leavesTheRestToMinecraft() {
		var state = state(3, random -> random::nextFloat, IndexType.INT);
		assertFalse(BackToFront.sort(state, room(3, IndexType.INT), VertexSorting.byDistance(new Vector3f())));
		assertFalse(BackToFront.sort(state, room(2, IndexType.INT), VertexSorting.DISTANCE_TO_ORIGIN));
		assertFalse(BackToFront.sort(state(0, random -> random::nextFloat, IndexType.INT), room(3, IndexType.INT),
				VertexSorting.DISTANCE_TO_ORIGIN));
		assertFalse(BackToFront.sort(state, room(3, IndexType.INT).order(ByteOrder.BIG_ENDIAN), VertexSorting.DISTANCE_TO_ORIGIN));
		assertFalse(BackToFront.sort(state, ByteBuffer.allocate(200).order(ByteOrder.nativeOrder()), VertexSorting.DISTANCE_TO_ORIGIN));
	}
}
