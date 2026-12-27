package de.raindancer118.damascium.engine;

import static org.junit.jupiter.api.Assertions.assertFalse;

import java.util.Arrays;
import net.minecraft.client.renderer.chunk.ChunkSectionLayer;
import org.joml.Vector3f;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.EnumSource;

class MeshSinkTest {
	/** The shader looks for {@link QuadPairs} in everything that can have holes. */
	@ParameterizedTest
	@EnumSource(names = {"CUTOUT", "TRANSLUCENT"})
	void nothingInTheDarkLooksLikeAPair(ChunkSectionLayer layer) {
		for (int[] plane : new int[][] {{0, 1, 0, 0, 0, 1}, {1, 0, 0, 0, 0, 1}, {1, 0, 0, 0, 1, 0}, {1, 0, 1, 0, 1, 0}}) {
			var corners = new Vector3f[4];
			for (int i = 0; i < 4; i++) {
				int one = i >> 1;
				int two = i + 1 >> 1 & 1;
				corners[i] = new Vector3f(one * plane[0] + two * plane[3], one * plane[1] + two * plane[4],
						one * plane[2] + two * plane[5]);
			}
			var sink = new MeshSink();
			var pour = new LiquidOutput(sink);
			pour.start(Layer.of(layer));
			// Before 26.1 a corner ends with the start of the next one
			for (int i = 0; i <= 4; i++) {
				var corner = corners[i & 3];
				pour.addVertex(corner.x, corner.y, corner.z, 0x102030, 0, 0, 0, 0, 0, 1, 0);
			}
			var mesh = new Mesh();
			sink.finish(mesh, 0, 0, 0);
			int[] quads = new int[mesh.total * Quads.INTS];
			mesh.quads.asIntBuffer().get(quads);
			mesh.free();
			for (int at = 0; at < quads.length; at += Quads.INTS) {
				assertFalse(QuadPairs.isPair(quads, at), () -> Arrays.toString(plane));
			}
		}
	}
}
