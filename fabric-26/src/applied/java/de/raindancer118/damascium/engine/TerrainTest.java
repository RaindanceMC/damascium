package de.raindancer118.damascium.engine;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.mojang.renderpearl.api.device.GpuDevice;
import de.raindancer118.damascium.vulkan.Software;
import java.util.ArrayList;
import java.util.List;
import java.util.Random;
import java.util.stream.IntStream;
import java.util.stream.Stream;
import net.minecraft.SharedConstants;
import net.minecraft.core.Holder;
import net.minecraft.server.Bootstrap;
import net.minecraft.world.level.biome.Biome;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.state.BlockState;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.MethodSource;

/** Draws sections of random blocks with Minecraft's meshes and pipelines and with ours, on Mesa's software Vulkan. */
class TerrainTest {
	private static GpuDevice device;
	private static Canvas canvas;
	private static BlockModels models;
	private static List<Holder<Biome>> biomes;
	private static List<String> before;

	@BeforeAll
	static void open() throws Exception {
		SharedConstants.tryDetectVersion();
		Bootstrap.bootStrap();
		device = Software.open();
		models = Looks.load(true);
		biomes = Place.biomes(new Random(5));
		canvas = new Canvas(device);
		before = device.getLastDebugMessages();
	}

	@AfterEach
	void nothingToComplainAbout() {
		assertEquals(before, device.getLastDebugMessages());
	}

	static final class Ours implements AutoCloseable {
		private final Scene scene;
		private final ComputeRenderer renderer;
		private final Section[] sections = new Section[Place.SECTIONS];
		/** Whether there was room for all of them. */
		private boolean isWhole = true;

		Ours(Scene scene, BlockModels models) {
			this(scene, models, new ComputeRenderer(Place.SECTIONS, Integer.MAX_VALUE, null, new QuadShapes()));
		}

		Ours(Scene scene, BlockModels models, ComputeRenderer renderer) {
			this.scene = scene;
			this.renderer = renderer;
			var place = scene.place;
			BlockTraits.forget(models);
			for (int i = 0; i < Place.SECTIONS; i++) {
				var section = sections[i] = new Section(i, place.x, Place.LOWEST + i, place.z);
				section.since = scene.since[i];
				var region = new Region(place.level, new MeshStyle(models, true, place.blend, renderer.shapes, null), place.x, section.y,
						place.z,
						place.chunks,
						new byte[9], new SectionCopies());
				var mesh = new Mesher().build(region, place.x, section.y, place.z, scene.camera);
				section.take(mesh);
				if (mesh.total > 0 && !renderer.store(section, mesh)) {
					isWhole = false;
				} else {
					renderer.show(section, mesh);
				}
				mesh.free();
			}
			renderer.flush();
		}

		Terrain terrain() {
			int[] farFirst = scene.farFirst.stream().mapToInt(i -> sections[i].id).filter(id -> id >= 0).toArray();
			int[] nearFirst = IntStream.range(0, farFirst.length).map(i -> farFirst[farFirst.length - 1 - i]).toArray();
			renderer.list(nearFirst, farFirst);
			renderer.startFrame(new ViewFrustum(scene.view, scene.projection, scene.camera, Canvas.SIZE, Canvas.SIZE));
			return renderer.prepare(Scene.NOW, Scene.FADE, Looks.ATLAS_WIDTH, Looks.atlasHeight);
		}

		@Override
		public void close() {
			renderer.close();
		}
	}

	static Stream<Canvas.Mode> modes() {
		return Stream.of(new Canvas.Mode(false, false, false, false, false), new Canvas.Mode(true, false, false, false, false),
				new Canvas.Mode(false, false, true, false, false),
				new Canvas.Mode(false, false, false, false, true), new Canvas.Mode(false, false, false, true, false),
				new Canvas.Mode(true, true, false, true, true));
	}

	@ParameterizedTest
	@MethodSource("modes")
	void looksLikeMinecrafts(Canvas.Mode mode) {
		var random = new Random(7);
		for (int round = 0; round < 6; round++) {
			var place = new Place(random, Place.landscape(random), 0.05 + 0.5 * random.nextDouble(), biomes);
			try (var scene = new Scene(models, random, place, 10 + 45 * random.nextDouble()); var ours = new Ours(scene, models)) {
				scene.compare(canvas, ours::terrain, mode, false, "round " + round + " " + mode);
			}
		}
	}

	/** Minecraft takes over with the next frame, and until then nothing may break. */
	@Test
	void saysWhenThereIsNoRoom() {
		var random = new Random(3);
		var place = new Place(random, Place.landscape(random), 0.3, biomes);
		try (var scene = new Scene(models, random, place, 20);
				var enough = new Ours(scene, models);
				var little = new Ours(scene, models, new ComputeRenderer(Place.SECTIONS, 4 * Quads.BLOCK, null, new QuadShapes()))) {
			assertTrue(enough.isWhole);
			assertFalse(little.isWhole);
			little.terrain();
		}
	}

	/** Nothing covers another there, so even the order cannot hide anything. */
	@Test
	void everyBlockAlone() {
		var all = new ArrayList<BlockState>();
		Block.BLOCK_STATE_REGISTRY.forEach(all::add);
		var random = new Random(9);
		for (int start = 0; start < all.size(); start += 4096) {
			var place = new Place(random, all.subList(start, Math.min(start + 512, all.size())), 0, biomes);
			try (var scene = new Scene(models, random, place, 40); var ours = new Ours(scene, models)) {
				scene.compare(canvas, ours::terrain, new Canvas.Mode(false, false, false, false, false), true, "states from " + start);
			}
		}
	}
}
