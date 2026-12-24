package de.raindancer118.damascium.shading;

import static org.junit.jupiter.api.Assertions.assertEquals;

import com.mojang.blaze3d.vertex.DefaultVertexFormat;
import java.nio.ByteBuffer;
import java.nio.ByteOrder;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import org.junit.jupiter.api.Test;

class SectionsTest {
	private static final int BYTES = DefaultVertexFormat.BLOCK.getVertexSize();

	/** @param corners three numbers each */
	private static ByteBuffer quad(int before, Direction normal, float... corners) {
		var buffer = ByteBuffer.allocate((before + 1) * 4 * BYTES).order(ByteOrder.nativeOrder());
		for (int i = 0; i < buffer.capacity(); i++) {
			buffer.put(i, (byte) 0x5A);
		}
		for (int corner = 0; corner < 4; corner++) {
			int at = (before * 4 + corner) * BYTES;
			for (int axis = 0; axis < 3; axis++) {
				buffer.putFloat(at + 4 * axis, corners[3 * corner + axis]);
			}
			buffer.put(at + BYTES - 4, (byte) (127 * normal.getStepX())).put(at + BYTES - 3, (byte) (127 * normal.getStepY()))
					.put(at + BYTES - 2, (byte) (127 * normal.getStepZ()));
		}
		return buffer;
	}

	private static ByteBuffer side(int x, int y, int z, Direction side) {
		var corners = new float[12];
		for (int corner = 0; corner < 4; corner++) {
			int along = corner == 1 || corner == 2 ? 1 : 0, across = corner >> 1;
			int deep = side.getAxisDirection() == Direction.AxisDirection.POSITIVE ? 1 : 0;
			corners[3 * corner] = x + side.getAxis().choose(deep, along, along);
			corners[3 * corner + 1] = y + side.getAxis().choose(along, deep, across);
			corners[3 * corner + 2] = z + side.getAxis().choose(across, across, deep);
		}
		return quad(2, side, corners);
	}

	@Test
	void aSideBelongsToTheBlockBehindIt() {
		for (var side : Direction.values()) {
			for (int at : new int[] {0, 7, 15}) {
				assertEquals(new BlockPos(at, 15 - at, 3), Sections.block(side(at, 15 - at, 3, side), 2), side + " of " + at);
			}
		}
	}

	/** Plants cross their block, water is seen from below too and still points up. */
	@Test
	void findsPlantsAndWater() {
		assertEquals(new BlockPos(4, 5, 6),
				Sections.block(quad(0, Direction.UP, 4.1F, 5, 6.1F, 4.9F, 5, 6.9F, 4.9F, 6, 6.9F, 4.1F, 6, 6.1F), 0));
		assertEquals(new BlockPos(4, 5, 6),
				Sections.block(quad(0, Direction.UP, 4, 5.001F, 6, 5, 5.001F, 6, 5, 5.001F, 7, 4, 5.001F, 7), 0));
		assertEquals(new BlockPos(4, 5, 6),
				Sections.block(quad(0, Direction.UP, 4, 5.888F, 6, 5, 5.888F, 6, 5, 5.888F, 7, 4, 5.888F, 7), 0));
	}

	/** Leaves and the like may reach out of their section. */
	@Test
	void staysInTheSection() {
		assertEquals(new BlockPos(0, 15, 15),
				Sections.block(quad(0, Direction.UP, -1, 17, 16, -0.5F, 17, 16, -0.5F, 17, 17, -1, 17, 17), 0));
	}

	/** The way the shader reads it, see Sources. */
	@Test
	void aMarkFitsIntoTheSpareBytes() {
		var buffer = side(1, 2, 3, Direction.UP);
		var before = side(1, 2, 3, Direction.UP);
		int mark = BlockMark.at(BlockMark.of(10_071, true, 13), 1, 2, 3);
		Sections.put(buffer, 2, mark);
		int read = 0;
		for (int corner = 0; corner < 4; corner++) {
			int word = (2 * 4 + corner) * 8 + 7;
			read |= buffer.getInt(4 * word) >>> 24 << 8 * corner;
			buffer.put(4 * word + 3, (byte) 0x5A);
		}
		assertEquals(mark, read);
		assertEquals(before, buffer);
	}
}
