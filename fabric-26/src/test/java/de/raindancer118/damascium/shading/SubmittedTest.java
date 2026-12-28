package de.raindancer118.damascium.shading;

import static org.junit.jupiter.api.Assertions.assertEquals;

import com.mojang.renderpearl.api.pipeline.IndexType;
import de.raindancer118.damascium.shaders.RenderStage;
import java.nio.ByteBuffer;
import java.nio.ByteOrder;
import java.util.List;
import org.junit.jupiter.api.Test;

class SubmittedTest {
	private static final int[] CORNERS = {0, 1, 2, 2, 3, 0};

	/** The pack stopped here with NoRisk: it says that there is nothing to sort, and then writes the indices of all quads. */
	@Test
	void thereIsRoomForEveryIndex() {
		var runs = List.of(run(0, 1), run(4, 2), run(8, 1));
		for (var type : IndexType.values()) {
			int count = 3 * CORNERS.length;
			var to = ByteBuffer.allocateDirect(count * type.bytes).order(ByteOrder.nativeOrder());
			// The last quad comes first
			var sorted = Submitted.sort(runs, count, type, to, here -> {
				for (int quad = 2; quad >= 0; quad--) {
					for (int corner : CORNERS) {
						if (type == IndexType.INT) {
							here.putInt(quad * 4 + corner);
						} else {
							here.putShort((short) (quad * 4 + corner));
						}
					}
				}
			});
			assertEquals(0, to.remaining());
			assertEquals(List.of(run(0, 1), run(6, 2), run(12, 1)), sorted);
		}
	}

	private static VertexMarks.Run run(int from, int entity) {
		return new VertexMarks.Run(from, entity, 0, 0, RenderStage.NONE);
	}
}
