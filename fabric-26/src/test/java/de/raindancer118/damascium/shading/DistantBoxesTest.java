package de.raindancer118.damascium.shading;

import static org.junit.jupiter.api.Assertions.assertEquals;

import com.seibel.distanthorizons.api.enums.rendering.EDhApiBlockMaterial;
import com.seibel.distanthorizons.api.objects.math.DhApiVec3d;
import com.seibel.distanthorizons.api.objects.render.DhApiRenderableBox;
import java.awt.Color;
import java.nio.ByteBuffer;
import java.nio.ByteOrder;
import org.joml.Vector3f;
import org.junit.jupiter.api.Test;

class DistantBoxesTest {
	/** As the program for boxes counts them. */
	private static final Vector3f[] SIDES = {new Vector3f(0, 0, -1), new Vector3f(0, 0, 1), new Vector3f(-1, 0, 0), new Vector3f(1, 0, 0),
		new Vector3f(0, -1, 0), new Vector3f(0, 1, 0)};

	private static Vector3f corner(int index) {
		return new Vector3f(DistantBoxes.CORNERS[3 * index], DistantBoxes.CORNERS[3 * index + 1], DistantBoxes.CORNERS[3 * index + 2]);
	}

	@Test
	void everySideLooksOutwards() {
		assertEquals(3 * 4 * SIDES.length, DistantBoxes.CORNERS.length);
		for (int side = 0; side < SIDES.length; side++) {
			var first = corner(4 * side);
			for (int next = 1; next < 3; next++) {
				var one = corner(4 * side + next).sub(first);
				var other = corner(4 * side + next + 1).sub(first);
				assertEquals(SIDES[side], one.cross(other).add(0, 0, 0), "side " + side);
			}
			float outside = SIDES[side].dot(1, 1, 1) > 0 ? 1 : 0;
			for (int i = 0; i < 4; i++) {
				assertEquals(outside, Math.abs(corner(4 * side + i).dot(SIDES[side])), "side " + side);
			}
		}
	}

	@Test
	void keepsPlacesFarAwayExactly() {
		var from = new DhApiVec3d(-29_999_983.25, 191.5, 15_000_016);
		var to = new DhApiVec3d(-29_999_971.25, 195.75, 15_000_017);
		var box = new DhApiRenderableBox(from, to, new Color(250, 128, 3, 77), EDhApiBlockMaterial.ILLUMINATED);
		var out = ByteBuffer.allocate(DistantBoxes.BOX_BYTES).order(ByteOrder.nativeOrder());

		DistantBoxes.write(box, out);

		assertEquals(0, out.remaining());
		out.flip();
		assertEquals(250, out.get() & 0xFF);
		assertEquals(128, out.get() & 0xFF);
		assertEquals(3, out.get() & 0xFF);
		assertEquals(77, out.get() & 0xFF);
		assertEquals(new Vector3f(12, 4.25F, 1), new Vector3f(out.getFloat(), out.getFloat(), out.getFloat()));
		int[] chunk = {out.getInt(), out.getInt(), out.getInt()};
		assertEquals(from.x, chunk[0] * 16.0 + out.getFloat());
		assertEquals(from.y, chunk[1] * 16.0 + out.getFloat());
		assertEquals(from.z, chunk[2] * 16.0 + out.getFloat());
		assertEquals(EDhApiBlockMaterial.ILLUMINATED.index, out.getInt());
	}
}
