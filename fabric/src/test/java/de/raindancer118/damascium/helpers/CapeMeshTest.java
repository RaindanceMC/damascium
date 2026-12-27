package de.raindancer118.damascium.helpers;

import static org.junit.jupiter.api.Assertions.assertEquals;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.stream.IntStream;
import org.junit.jupiter.api.Test;
import org.joml.Vector3f;

class CapeMeshTest {
	private static final int SIDES = 2 * (Cloth.COLUMNS - 1) * (Cloth.ROWS - 1);

	/** The corners with their normals. */
	private static final class Seen implements VertexConsumer {
		final List<Vector3f> places = new ArrayList<>();
		final List<Vector3f> normals = new ArrayList<>();

		@Override
		public VertexConsumer addVertex(float x, float y, float z) {
			places.add(new Vector3f(x, y, z));
			return this;
		}

		@Override
		public VertexConsumer setColor(int red, int green, int blue, int alpha) {
			return this;
		}

		@Override
		public VertexConsumer setUv(float u, float v) {
			return this;
		}

		@Override
		public VertexConsumer setUv1(int u, int v) {
			return this;
		}

		@Override
		public VertexConsumer setUv2(int u, int v) {
			return this;
		}

		@Override
		public VertexConsumer setNormal(float x, float y, float z) {
			normals.add(new Vector3f(x, y, z));
			return this;
		}
	}

	/** Cloth with folds from top to bottom, whose normals only depend on the column. */
	private static Seen draw(boolean isRounded) {
		var places = new float[3 * Cloth.POINTS];
		var normals = new float[3 * Cloth.POINTS];
		for (int i = 0; i < Cloth.POINTS; i++) {
			int column = i % Cloth.COLUMNS;
			places[3 * i] = column;
			places[3 * i + 1] = i / Cloth.COLUMNS;
			places[3 * i + 2] = 0.5F * (float) Math.sin(column);
			var normal = new Vector3f(-0.5F * (float) Math.cos(column), 0, 1).normalize();
			normals[3 * i] = normal.x;
			normals[3 * i + 2] = normal.z;
		}
		var seen = new Seen();
		CapeMesh.write(places, normals, isRounded, new PoseStack().last(), seen, 0, 0);
		assertEquals(seen.places.size(), seen.normals.size());
		return seen;
	}

	/** Two faces that meet have the same light along their common edge, so nobody sees where one ends. */
	@Test
	void roundedFacesMeetInTheSameLight() {
		var seen = draw(true);
		var byPlace = new HashSet<List<Object>>();
		var places = new HashSet<Vector3f>();
		int[] sides = sides(seen);
		assertEquals(SIDES, sides.length);
		for (int first : sides) {
			for (int i = first; i < first + 4; i++) {
				byPlace.add(List.of(seen.places.get(i), seen.normals.get(i)));
				places.add(seen.places.get(i));
			}
		}
		assertEquals(places.size(), byPlace.size(), "a corner has one normal, no matter which face it belongs to");
		assertEquals(2 * Cloth.POINTS, places.size());
	}

	/** Packs that take the normal of one corner for a whole triangle would light both halves of a face differently. */
	@Test
	void allCornersOfAFlatFaceHaveTheSameNormal() {
		var seen = draw(false);
		for (int first = 0; first < seen.normals.size(); first += 4) {
			assertEquals(1, new HashSet<>(seen.normals.subList(first, first + 4)).size());
		}
	}

	/** Both say the same about where something is, whatever they say about the light. */
	@Test
	void theShapeIsTheSame() {
		assertEquals(draw(true).places, draw(false).places);
	}

	/** @return where the faces of the outer side and the lining begin. The edges between them are much smaller */
	private static int[] sides(Seen seen) {
		return IntStream.range(0, seen.places.size() / 4).map(i -> 4 * i)
				.filter(i -> seen.places.get(i).distance(seen.places.get(i + 2)) > 1.2F).toArray();
	}
}
