package de.raindancer118.damascium.lod;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;

import java.nio.ByteBuffer;
import java.nio.ByteOrder;
import java.util.Arrays;
import org.junit.jupiter.api.Test;

class LodFacesTest {
	private static final int DOWN = 0;
	private static final int UP = 1;
	private static final int NORTH = 2;
	private static final int EAST = 5;

	private final ByteBuffer buffer = ByteBuffer.allocateDirect(4096).order(ByteOrder.nativeOrder());

	private void quad(int normal, int[]... corners) {
		for (var corner : corners) {
			buffer.putShort((short) corner[0]).putShort((short) corner[1]).putShort((short) corner[2]).putShort((short) 0);
			buffer.putInt(-1).put((byte) 0).put((byte) normal).putShort((short) 0);
		}
	}

	private void up(int y) {
		quad(UP, new int[] {0, y, 0}, new int[] {0, y, 4}, new int[] {4, y, 4}, new int[] {4, y, 0});
	}

	private void east(int x) {
		quad(EAST, new int[] {x, 4, 0}, new int[] {x, 4, 4}, new int[] {x, 0, 4}, new int[] {x, 0, 0});
	}

	private LodFaces scan() {
		buffer.flip();
		return LodFaces.scan(buffer, 16);
	}

	private static int[] drawn(LodFaces faces, double x, double y, double z) {
		var out = new int[16];
		int runs = faces.visibleRuns(x, y, z, out);
		return Arrays.copyOf(out, runs * 2);
	}

	@Test
	void skipsFacesTheCameraIsBehind() {
		up(60);
		up(70);
		east(8);
		var faces = scan();
		assertArrayEquals(new int[] {0, 3}, drawn(faces, 100, 100, 0), "above and east: everything");
		assertArrayEquals(new int[] {2, 1}, drawn(faces, 100, 20, 0), "below the tops");
		assertArrayEquals(new int[] {0, 2}, drawn(faces, -100, 100, 0), "west of the east faces");
		assertArrayEquals(new int[] {}, drawn(faces, -100, 20, 0));
	}

	@Test
	void measuresDistanceLikeShaderPacksDo() {
		up(60);
		up(70);
		var faces = scan();
		assertEquals(5, faces.nearest(7, 65, 8), 1e-9, "3 and 4 blocks beside the box");
		assertEquals(30, faces.nearest(7, 100, 8), 1e-9, "height counts on its own");
		assertEquals(Math.sqrt(49 + 64), faces.farthest(7, 65, 8), 1e-9);
		assertEquals(0, faces.nearest(2, 65, 2), 1e-9);
	}

	@Test
	void keepsFacesWithinOneBlockOfTheCamera() {
		up(60);
		assertArrayEquals(new int[] {0, 1}, drawn(scan(), 0, 59.5, 0));
	}

	@Test
	void alwaysDrawsWhatIsNotAPlainBoxFace() {
		quad(NORTH, new int[] {0, 0, 0}, new int[] {0, 4, 0}, new int[] {4, 4, 4}, new int[] {4, 0, 4});
		quad(DOWN, new int[] {0, 9, 0}, new int[] {0, 9, 4}, new int[] {4, 9, 4}, new int[] {4, 9, 0});
		assertArrayEquals(new int[] {0, 2}, drawn(scan(), 0, 0, 999), "slanted, and wound against its normal");
	}

	@Test
	void readsCoordinatesAsUnsigned() {
		up(40000);
		var faces = scan();
		assertArrayEquals(new int[] {}, drawn(faces, 0, 39000, 0));
		assertEquals(40000, faces.maxY);
	}

	@Test
	void knowsItsBounds() {
		up(60);
		east(8);
		var faces = scan();
		assertArrayEquals(new int[] {0, 0, 0, 8, 60, 4},
				new int[] {faces.minX, faces.minY, faces.minZ, faces.maxX, faces.maxY, faces.maxZ});
		assertEquals(0, buffer.position(), "the upload still needs the buffer");
	}
}
