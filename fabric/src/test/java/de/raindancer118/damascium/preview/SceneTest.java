package de.raindancer118.damascium.preview;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertTrue;

import net.minecraft.SharedConstants;
import net.minecraft.server.Bootstrap;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

class SceneTest {
	private static Scene scene;

	@BeforeAll
	static void start() {
		SharedConstants.tryDetectVersion();
		Bootstrap.bootStrap();
		scene = new Scene();
	}

	private static BlockState at(Scene.Column[] columns, int fromX, int fromZ, int x, int y, int z) {
		var column = columns[(z - fromZ >> 4) * 3 + (x - fromX >> 4)];
		return column.at(x & 15, y, z & 15);
	}

	/** Trees and the camp reach over the edges of chunks. Whichever is built first, both have to know their part. */
	@Test
	void aChunkIsTheSameWheneverItIsBuilt() {
		for (int[] chunk : new int[][] {{0, 0}, {-2, 0}, {-9, 7}, {40, -31}}) {
			var once = scene.column(chunk[0], chunk[1]);
			scene.column(chunk[0] + 1, chunk[1]);
			var again = new Scene().column(chunk[0], chunk[1]);
			for (int y = Scene.BOTTOM; y < Scene.TOP; y++) {
				for (int i = 0; i < 256; i++) {
					assertSame(once.at(i & 15, y, i >> 4), again.at(i & 15, y, i >> 4));
				}
			}
		}
	}

	@Test
	void treesAreNotCutOff() {
		int trunks = 0;
		for (int chunkX = -14; chunkX < -4; chunkX += 3) {
			for (int chunkZ = 4; chunkZ < 14; chunkZ += 3) {
				var columns = new Scene.Column[9];
				for (int i = 0; i < 9; i++) {
					columns[i] = scene.column(chunkX + i % 3, chunkZ + i / 3);
				}
				int fromX = chunkX << 4;
				int fromZ = chunkZ << 4;
				for (int x = fromX + 16; x < fromX + 32; x++) {
					for (int z = fromZ + 16; z < fromZ + 32; z++) {
						for (int y = 60; y < 200; y++) {
							var state = at(columns, fromX, fromZ, x, y, z);
							if (state.is(Blocks.OAK_LOG) && at(columns, fromX, fromZ, x, y + 1, z).is(Blocks.OAK_LEAVES)) {
								trunks++;
								for (int side = 0; side < 4; side++) {
									assertTrue(
											at(columns, fromX, fromZ, x + (side == 0 ? 1 : side == 1 ? -1 : 0), y,
													z + (side == 2 ? 1 : side == 3 ? -1 : 0)).is(Blocks.OAK_LEAVES),
											"an oak at " + x + " " + y + " " + z + " lacks leaves");
								}
							}
						}
					}
				}
			}
		}
		assertTrue(trunks > 5, "only " + trunks + " oaks");
	}

	@Test
	void nothingIsInFrontOfTheCamera() {
		var here = scene.column(0, 0);
		for (int y = scene.ground(0, 0) + 3; y < Scene.TOP; y++) {
			assertTrue(here.at(0, y, 0).isAir());
		}
		assertTrue(Scene.CAMERA_Y > scene.ground(0, 0) + 5);
	}

	/** In how many of a hundred directions of the window something comes up behind what was the horizon before. */
	private static int rising(int before, int after) {
		int rising = 0;
		for (int i = 0; i < 100; i++) {
			double aside = (i - 49.5) / 50 * 0.58;
			double last = 0;
			double highest = 0;
			for (double ahead = 20; ahead < after; ahead += 4) {
				double height = Math.max(scene.ground(Scene.x(ahead, ahead * aside), Scene.z(ahead, ahead * aside)), Scene.SEA) + 1
						- Scene.CAMERA_Y;
				double slope = height / ahead;
				if (ahead < before) {
					last = Math.max(last, slope);
				}
				highest = Math.max(highest, slope);
			}
			rising += highest > last + 0.015 ? 1 : 0;
		}
		return rising;
	}

	/** Otherwise nobody would see what the render distance does. */
	@Test
	void everyRenderDistanceShowsSomethingNew() {
		for (int distance = 128; distance < 2048; distance *= 2) {
			int rising = rising(distance, distance * 2);
			assertTrue(rising >= 20, "from " + distance + " on only in " + rising + " of 100 directions");
		}
	}

	@Test
	void lightFallsFromTheSkyAndEndsInTheGround() {
		var column = scene.column(-3, 5);
		int ground = scene.ground(-40, 88);
		assertEquals(15, column.sky(8, Math.max(ground, Scene.SEA) + 40, 8));
		assertEquals(0, column.sky(8, ground - 3, 8));
	}

	/** The roof of the hut keeps the sun out, the lantern below it is the light. */
	@Test
	void theHutIsLitFromWithin() {
		var hut = scene.column(Scene.HUT_X >> 4, Scene.HUT_Z >> 4);
		int x = Scene.HUT_X & 15;
		int z = Scene.HUT_Z & 15;
		assertTrue(hut.sky(x, Scene.HUT_Y + 1, z) < 15);
		assertTrue(hut.lamps(x, Scene.HUT_Y + 1, z) > 10);
	}
}
