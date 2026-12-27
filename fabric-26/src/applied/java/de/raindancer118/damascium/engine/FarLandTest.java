package de.raindancer118.damascium.engine;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.mojang.renderpearl.api.device.GpuDevice;
import com.mojang.renderpearl.api.textures.GpuTextureView;
import de.raindancer118.damascium.Settings;
import de.raindancer118.damascium.vulkan.Software;
import java.util.List;
import java.util.Random;
import java.util.stream.IntStream;
import net.minecraft.SharedConstants;
import net.minecraft.core.BlockPos;
import net.minecraft.server.Bootstrap;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

/** Far terrain in the passes of Minecraft. */
class FarLandTest {
	private static final Canvas.Mode USUAL = new Canvas.Mode(false, false, false, false, false);
	private static final int SIZE = 4096;
	private static final int BELOW = 30;

	/** What the game would say. */
	private record Sight(Canvas canvas) implements FarEye {
		@Override
		public int height() {
			return Canvas.SIZE;
		}

		@Override
		public int nearBlocks() {
			return 96;
		}

		@Override
		public boolean isPaused() {
			return false;
		}

		@Override
		public GpuTextureView atlas() {
			return canvas.withoutHoles;
		}
	}

	/** A world without any chunk, but with land below that never ends. */
	private static final class EmptyWorld implements AutoCloseable {
		private final GpuDevice device = Software.open();
		private final List<String> before = device.getLastDebugMessages();
		private final Canvas canvas;
		private final Scene scene;
		private final Engine engine;
		/** Null until it is drawn, what is sent for it only lasts until the next picture. */
		private FarTerrain.Mesh land;
		private final BlockPos corner;

		EmptyWorld() throws Exception {
			var models = Looks.load(true);
			int horizon = Settings.get().horizon;
			Settings.get().horizon = 64;
			canvas = new Canvas(device);
			Settings.get().horizon = horizon;
			var random = new Random(4);
			var place = new Place(random, Place.landscape(random), 0.3, Place.biomes(new Random(5)));
			scene = new Scene(models, random, place, 20);
			engine = new Engine(place.level, (section, read) -> {}, 6, new MeshStyle(models, true, place.blend, null));
			engine.project(scene.projection);
			corner = BlockPos.containing(scene.camera).offset(-SIZE / 2, -BELOW, -SIZE / 2);
		}

		int[] empty() {
			return draw(null);
		}

		/** @param near where the land is left out */
		int[] withLand(NearSections near) {
			return withLand(near, 0);
		}

		/** @param finer see {@link FarTerrain#list(FarTerrain.Mesh, int, int, int, int, int)} */
		int[] withLand(NearSections near, int finer) {
			if (land == null) {
				var faces = new FarFaces();
				faces.add(FarFaces.UP, 0, 0, 0, SIZE, SIZE, 0xF0, 1, 0xFF20C040, 0, 0);
				land = FarTerrain.get().add(FarTerrain.pack(faces), false);
			}
			var painter = new FarPainter(new Sight(canvas));
			painter.draw((terrain, layer, frustum) -> {
				terrain.leaveOut(near);
				terrain.beginList();
				if (layer == FarPainter.Layer.OPAQUE) {
					terrain.list(land, corner.getX(), corner.getY(), corner.getZ(), finer, SIZE / 4);
				}
			}, scene.view, scene.projection, scene.camera, SIZE);
			return draw(FarPainter.takeReady());
		}

		private int[] draw(FarPainter far) {
			canvas.look(scene.projection, scene.camera);
			var terrain = engine.prepare(scene.view, scene.camera, Looks.ATLAS_WIDTH, Looks.atlasHeight, Canvas.SIZE, Canvas.SIZE);
			terrain.goOnWith(far);
			var picture = canvas.draw(terrain, USUAL, true);
			engine.endFrame();
			FarPainter.endFrame();
			return picture.colors();
		}

		@Override
		public void close() {
			FarTerrain.get().leaveOut(NearSections.NONE);
			engine.close();
			scene.close();
			assertEquals(before, device.getLastDebugMessages());
		}
	}

	@BeforeAll
	static void start() {
		SharedConstants.tryDetectVersion();
		Bootstrap.bootStrap();
	}

	/** While the world opens there is land far away before any chunk nearby is ready. */
	@Test
	void isThereBeforeAnyChunk() throws Exception {
		try (var world = new EmptyWorld()) {
			int[] empty = world.empty();
			assertCovered(empty, world.withLand(NearSections.NONE));
			assertArrayEquals(empty, world.empty());
		}
	}

	/** Sections that become ready are added to the same object. */
	@Test
	void isGoneOnceItsBlocksAreDrawn() throws Exception {
		try (var world = new EmptyWorld()) {
			int[] empty = world.empty();
			int x = world.corner.getX() >> 4;
			int y = world.corner.getY() - 1 >> 4;
			int z = world.corner.getZ() >> 4;
			var near = new NearSections(x, y, z, 2, 2);
			var others = new NearSections(x, y, z, 2, 2);
			others.add(x, y, z);
			assertCovered(empty, world.withLand(near));
			var none = new NearSections(x, y, z, 2, 2);
			// With a shader pack, a picture takes turns between three of them
			for (int picture = 0; picture < 2; picture++) {
				assertCovered(empty, world.withLand(near));
				assertArrayEquals(empty, world.withLand(others));
				assertCovered(empty, world.withLand(none));
			}
			near.add(x, y, z);
			assertArrayEquals(empty, world.withLand(near));
		}
	}

	/** The only face of the land begins in the first of its parts. */
	@Test
	void isGoneWhereAFinerTileIsDrawn() throws Exception {
		try (var world = new EmptyWorld()) {
			int[] empty = world.empty();
			assertCovered(empty, world.withLand(NearSections.NONE, 0xFFFE));
			assertArrayEquals(empty, world.withLand(NearSections.NONE, 1));
		}
	}

	private static void assertCovered(int[] empty, int[] picture) {
		long changed = IntStream.range(0, picture.length).filter(i -> picture[i] != empty[i]).count();
		assertTrue(changed > picture.length / 2, changed + " of " + picture.length);
	}
}
