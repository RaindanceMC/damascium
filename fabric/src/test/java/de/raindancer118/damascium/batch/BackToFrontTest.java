package de.raindancer118.damascium.batch;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.mojang.blaze3d.vertex.BufferBuilder;
import com.mojang.blaze3d.vertex.ByteBufferBuilder;
import com.mojang.blaze3d.vertex.DefaultVertexFormat;
import com.mojang.blaze3d.vertex.MeshData;
import com.mojang.blaze3d.vertex.VertexFormat;
import com.mojang.blaze3d.vertex.VertexSorting;
import java.util.Random;
import java.util.function.Function;
import java.util.function.Supplier;
import org.joml.Vector3f;
import org.junit.jupiter.api.Test;

/** Lemma 26. */
class BackToFrontTest {
	private static final float[] ODD = {0, -0f, Float.NaN, Float.POSITIVE_INFINITY, Float.NEGATIVE_INFINITY, Float.MIN_VALUE,
		-Float.MIN_VALUE, Float.MAX_VALUE, -Float.MAX_VALUE, 1, -1};

	private interface Corner {
		float next();
	}

	private static MeshData mesh(ByteBufferBuilder room, int quads, long seed, Function<Random, Corner> kind) {
		var random = new Random(seed);
		var corner = kind.apply(random);
		var builder = new BufferBuilder(room, VertexFormat.Mode.QUADS, DefaultVertexFormat.POSITION_COLOR);
		for (int i = 0; i < 4 * quads; i++) {
			builder.addVertex(corner.next(), corner.next(), corner.next()).setColor(random.nextInt());
		}
		return builder.buildOrThrow();
	}

	private static byte[] indices(Supplier<MeshData> made, boolean ours, ByteBufferBuilder room, VertexSorting sorting) {
		try (var mesh = made.get()) {
			if (ours) {
				assertTrue(BackToFront.sort(mesh, room, sorting));
			} else {
				mesh.sortQuads(room, sorting);
			}
			var bytes = new byte[mesh.indexBuffer().remaining()];
			mesh.indexBuffer().get(bytes);
			return bytes;
		}
	}

	private static void compare(int quads, Function<Random, Corner> kind) {
		for (var sorting : new VertexSorting[] {VertexSorting.DISTANCE_TO_ORIGIN, VertexSorting.ORTHOGRAPHIC_Z}) {
			long seed = 31L * quads;
			try (var one = new ByteBufferBuilder(256); var other = new ByteBufferBuilder(256)) {
				var minecrafts = indices(() -> mesh(one, quads, seed, kind), false, one, sorting);
				assertEquals(6 * quads * (4 * quads > 65535 ? 4 : 2), minecrafts.length);
				assertArrayEquals(minecrafts, indices(() -> mesh(other, quads, seed, kind), true, other, sorting), quads + " quads");
			}
		}
	}

	@Test
	void findsMinecraftsOrder() {
		for (int quads : new int[] {1, 2, 3, 44, 45, 191, 192, 193, 1000, 5000, 16383, 16384, 40000}) {
			compare(quads, random -> () -> random.nextFloat(-64, 64));
		}
	}

	@Test
	void equalDistancesKeepTheirOrder() {
		for (int quads : new int[] {30, 190, 700, 20000}) {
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
		try (var room = new ByteBufferBuilder(256)) {
			try (var mesh = mesh(room, 3, 1, random -> random::nextFloat)) {
				assertFalse(BackToFront.sort(mesh, room, VertexSorting.byDistance(new Vector3f())));
			}
			var lines = new BufferBuilder(room, VertexFormat.Mode.TRIANGLES, DefaultVertexFormat.POSITION);
			for (int i = 0; i < 3; i++) {
				lines.addVertex(i, i, i);
			}
			try (var mesh = lines.buildOrThrow()) {
				assertFalse(BackToFront.sort(mesh, room, VertexSorting.DISTANCE_TO_ORIGIN));
			}
		}
	}
}
