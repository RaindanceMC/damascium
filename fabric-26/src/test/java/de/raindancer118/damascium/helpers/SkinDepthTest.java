package de.raindancer118.damascium.helpers;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.EnumSet;
import java.util.HashMap;
import net.minecraft.client.model.geom.ModelPart;
import net.minecraft.core.Direction;
import org.joml.Vector3f;
import org.joml.Vector3fc;
import org.junit.jupiter.api.Test;

class SkinDepthTest {
	private static final float CLOSE = 1e-5F;

	/** Like the jacket: 8 pixels wide, 12 high and 4 deep. */
	private static ModelPart.Cube jacket() {
		return new ModelPart.Cube(16, 32, -4, 0, -2, 8, 12, 4, 0.25F, 0.25F, 0.25F, false, 64, 64, EnumSet.allOf(Direction.class));
	}

	@Test
	void everyPixelHasFourWalls() {
		int front = 1 + 2 * 8 + 2 * 12;
		int side = 1 + 2 * 4 + 2 * 12;
		int top = 1 + 2 * 8 + 2 * 4;
		assertEquals(2 * (front + side + top), SkinDepth.deepened(jacket()).polygons.length);
	}

	@Test
	void everythingFacesAwayFromItsPixel() {
		var flat = jacket();
		float outside = Math.signum(SkinDepth.facing(flat.polygons[0].vertices(), flat.polygons[0].normal()));
		for (var polygon : SkinDepth.deepened(flat).polygons) {
			assertEquals(1, polygon.normal().length(), CLOSE);
			assertEquals(outside, Math.signum(SkinDepth.facing(polygon.vertices(), polygon.normal())));
		}
	}

	/** Otherwise the color of the neighbour would show. */
	@Test
	void wallsHaveTheColorOfOnePixel() {
		int outer = 0;
		for (var polygon : SkinDepth.deepened(jacket()).polygons) {
			float width = 0;
			float height = 0;
			for (var corner : polygon.vertices()) {
				width = Math.max(width, Math.abs(corner.u() - polygon.vertices()[0].u()) * 64);
				height = Math.max(height, Math.abs(corner.v() - polygon.vertices()[0].v()) * 64);
			}
			if (width > CLOSE && height > CLOSE) {
				outer++;
				continue;
			}
			float across = 64 * (width > CLOSE ? polygon.vertices()[0].v() : polygon.vertices()[0].u());
			assertEquals(0.5F, across - (float) Math.floor(across), 1e-3F);
		}
		assertEquals(6, outer);
	}

	/** Two faces at the same place would flicker. */
	@Test
	void nothingLiesInTheOuterSidesButThese() {
		var polygons = SkinDepth.deepened(jacket()).polygons;
		var sides = new HashMap<Vector3fc, Float>();
		for (var polygon : polygons) {
			sides.merge(side(polygon), distance(polygon), Math::max);
		}
		int outer = 0;
		for (var polygon : polygons) {
			outer += distance(polygon) > sides.get(side(polygon)) - 0.01F ? 1 : 0;
		}
		assertEquals(6, outer);
	}

	/** A normal without -0, which is another one for a map. */
	private static Vector3f side(ModelPart.Polygon polygon) {
		return polygon.normal().add(0, 0, 0, new Vector3f());
	}

	private static Vector3f at(ModelPart.Vertex corner) {
		return new Vector3f(corner.x(), corner.y(), corner.z());
	}

	private static float distance(ModelPart.Polygon polygon) {
		return at(polygon.vertices()[0]).dot(polygon.normal());
	}

	@Test
	void wallsReachDownToTheSkin() {
		var flat = jacket();
		var place = new Vector3f();
		for (var polygon : SkinDepth.deepened(flat).polygons) {
			boolean isWall = polygon.vertices()[0].u() == polygon.vertices()[3].u()
					&& polygon.vertices()[0].v() == polygon.vertices()[3].v()
					|| polygon.vertices()[0].u() == polygon.vertices()[1].u() && polygon.vertices()[0].v() == polygon.vertices()[1].v();
			int onSkin = 0;
			for (var corner : polygon.vertices()) {
				place.set(corner.x(), corner.y(), corner.z());
				if (place.x == -4 || place.x == 4 || place.y == 0 || place.y == 12 || place.z == -2 || place.z == 2) {
					onSkin++;
				}
			}
			assertTrue(isWall ? onSkin >= 2 : onSkin == 0);
		}
	}
}
