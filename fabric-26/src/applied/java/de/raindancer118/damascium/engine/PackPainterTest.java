package de.raindancer118.damascium.engine;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.mojang.renderpearl.api.device.GpuDevice;
import com.mojang.renderpearl.api.textures.GpuTexture;
import com.mojang.renderpearl.api.textures.GpuTextureView;
import com.mojang.renderpearl.backend.opengl.GlTexture;
import de.raindancer118.damascium.engine.GlState;
import de.raindancer118.damascium.shading.BlockMark;
import de.raindancer118.damascium.shading.TerrainPasses;
import de.raindancer118.damascium.shading.Texts;
import de.raindancer118.damascium.vulkan.Software;
import java.util.Arrays;
import java.util.EnumMap;
import java.util.Map;
import java.util.Objects;
import java.util.Random;
import java.util.function.IntPredicate;
import java.util.stream.IntStream;
import java.util.stream.Stream;
import net.minecraft.SharedConstants;
import net.minecraft.client.renderer.culling.Frustum;
import net.minecraft.server.Bootstrap;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import org.joml.Matrix4f;
import org.joml.Vector3f;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.lwjgl.opengl.GL11C;
import org.lwjgl.opengl.GL13C;
import org.lwjgl.opengl.GL20C;
import org.lwjgl.opengl.GL30C;
import org.lwjgl.opengl.GL45C;

/** Terrain with a shader pack looks the same whether its depth is drawn first or not. See docs/PROOF.md, lemma 10. */
class PackPainterTest {
	private static final int DISTANCE = 6;
	private static final int SIZE = 256;
	private static final int USES = GpuTexture.USAGE_RENDER_ATTACHMENT | GpuTexture.USAGE_TEXTURE_BINDING | GpuTexture.USAGE_COPY_DST;
	private static final String VERTEX = """
			uniform mat4 view;
			uniform mat4 projection;
			uniform vec2 moves;
			out vec4 color;
			out vec2 place;
			void main() {
				damascium_inputs();
				vec3 at = iris_Position;
				if (HOLES) at.xz += moves.x * sin(at.yx * 3.0);
				at.y -= moves.y * dot(at.xz, at.xz);
				gl_Position = projection * view * vec4(at, 1.0);
				color = vec4(iris_Color.rgb * (0.5 + 0.5 * abs(iris_Normal)), iris_Color.a);
				place = iris_UV0;
				damascium_outputs();
			}
			""";
	private static final String FRAGMENT = """
			uniform sampler2D atlas;
			in vec4 color;
			in vec2 place;
			out vec4 seen;
			void main() {
				vec4 texel = textureLod(atlas, place, 0.0);
				if (HOLES && texel.a < 0.5) discard;
				seen = DEPTH ? vec4(1.0) : vec4(texel.rgb * color.rgb, 1.0);
			}
			""";

	/** A pack that shows textures and which way a face looks. What its programs for the depth say about colors is wrong on purpose. */
	private static final class Plain implements TerrainPasses {
		private final int framebuffer = GL30C.glGenFramebuffers();
		private final int atlas;
		private final Program[] programs = new Program[2 * Layer.OPAQUE];
		private int depthsDrawn;
		/** How far plants sway, and how round the world is. */
		private float sways;
		private float bends;
		private boolean reshapes;

		Plain(GpuTextureView color, GpuTextureView depth) {
			atlas = noise();
			GlState._glBindFramebuffer(GL30C.GL_FRAMEBUFFER, framebuffer);
			attach(GL30C.GL_COLOR_ATTACHMENT0, color);
			attach(GL30C.GL_DEPTH_ATTACHMENT, depth);
			assertEquals(GL30C.GL_FRAMEBUFFER_COMPLETE, GL30C.glCheckFramebufferStatus(GL30C.GL_FRAMEBUFFER));
		}

		private static void attach(int to, GpuTextureView picture) {
			GL30C.glFramebufferTexture2D(GL30C.GL_FRAMEBUFFER, to, GL11C.GL_TEXTURE_2D, ((GlTexture) picture.texture()).glId(), 0);
		}

		/** Many holes, and every shift shows. */
		private static int noise() {
			int texture = GL11C.glGenTextures();
			GlState._activeTexture(GL13C.GL_TEXTURE0);
			GlState._bindTexture(texture);
			GL11C.glTexImage2D(GL11C.GL_TEXTURE_2D, 0, GL11C.GL_RGBA8, Looks.ATLAS_WIDTH, Looks.atlasHeight, 0, GL11C.GL_RGBA,
					GL11C.GL_UNSIGNED_BYTE, new Random(11).ints((long) Looks.ATLAS_WIDTH * Looks.atlasHeight).toArray());
			GL11C.glTexParameteri(GL11C.GL_TEXTURE_2D, GL11C.GL_TEXTURE_MIN_FILTER, GL11C.GL_NEAREST);
			GL11C.glTexParameteri(GL11C.GL_TEXTURE_2D, GL11C.GL_TEXTURE_MAG_FILTER, GL11C.GL_NEAREST);
			return texture;
		}

		void clear() {
			GlState._glBindFramebuffer(GL30C.GL_FRAMEBUFFER, framebuffer);
			GlState._viewport(0, 0, SIZE, SIZE);
			GlState._disableScissorTest();
			GlState._colorMask(15);
			GlState._depthMask(true);
			GL11C.glClearColor(1, 0, 1, 1);
			GL11C.glClearDepth(1);
			GL11C.glClear(GL11C.GL_COLOR_BUFFER_BIT | GL11C.GL_DEPTH_BUFFER_BIT);
		}

		int[] colors() {
			GlState._glBindFramebuffer(GL30C.GL_FRAMEBUFFER, framebuffer);
			int[] pixels = new int[SIZE * SIZE];
			GL11C.glReadPixels(0, 0, SIZE, SIZE, GL11C.GL_RGBA, GL11C.GL_UNSIGNED_BYTE, pixels);
			return pixels;
		}

		float[] depths() {
			GlState._glBindFramebuffer(GL30C.GL_FRAMEBUFFER, framebuffer);
			float[] pixels = new float[SIZE * SIZE];
			GL11C.glReadPixels(0, 0, SIZE, SIZE, GL11C.GL_DEPTH_COMPONENT, GL11C.GL_FLOAT, pixels);
			return pixels;
		}

		private static Program program(int layer, boolean isDepth) {
			String head = "#define HOLES " + (layer != Layer.SOLID) + "\n#define DEPTH "
					+ isDepth + "\n";
			return Program.link("plain",
					Program.compile(GL20C.GL_VERTEX_SHADER, "#version 430 core\n#pragma STDGL invariant(all)\n" + head + BlockMark.DECODE
							+ Texts.lines(PackPainter.inputs(layer, false)) + VERTEX),
					Program.compile(GL20C.GL_FRAGMENT_SHADER, "#version 430 core\n" + head + FRAGMENT));
		}

		private int begin(int layer, boolean isDepth, Matrix4f view, Matrix4f projection) {
			int at = isDepth ? Layer.OPAQUE + layer : layer;
			if (programs[at] == null) {
				programs[at] = program(layer, isDepth);
			}
			int id = programs[at].id();
			GlState._glBindFramebuffer(GL30C.GL_FRAMEBUFFER, framebuffer);
			GlState._viewport(0, 0, SIZE, SIZE);
			GlState._glUseProgram(id);
			programs[at].set("view", view);
			programs[at].set("projection", projection);
			programs[at].set("atlas", 0);
			programs[at].set("moves", sways, bends);
			GlState._activeTexture(GL13C.GL_TEXTURE0);
			GlState._bindTexture(atlas);
			return id;
		}

		@Override
		public int begin(int layer, Matrix4f view, Matrix4f projection) {
			return begin(layer, false, view, projection);
		}

		@Override
		public boolean hasDepth() {
			return true;
		}

		@Override
		public int beginDepth(int layer, Matrix4f view, Matrix4f projection) {
			depthsDrawn++;
			return begin(layer, true, view, projection);
		}

		@Override
		public void end() {}

		@Override
		public boolean reshapes() {
			return reshapes;
		}

		@Override
		public int depthTexture() {
			throw new AssertionError();
		}

		@Override
		public int width() {
			return SIZE;
		}

		@Override
		public int height() {
			return SIZE;
		}

		@Override
		public boolean isShadow() {
			return false;
		}

		@Override
		public float shadowReach() {
			return 0;
		}

		@Override
		public float shadowDepth() {
			return 0;
		}

		@Override
		public boolean everyShadow() {
			return false;
		}

		@Override
		public float closeReach() {
			return 0;
		}

		@Override
		public Vector3f lightDirection() {
			return new Vector3f(0, 1, 0);
		}

		@Override
		public int id(BlockState state) {
			return 7;
		}

		@Override
		public int layer(BlockState state, int layer) {
			return layer;
		}

		@Override
		public boolean shadesItself() {
			return false;
		}

		@Override
		public boolean occlusionInAlpha() {
			return false;
		}

		@Override
		public float occlusion() {
			return 1;
		}

		@Override
		public boolean needsMeshesOf(TerrainPasses other) {
			return false;
		}
	}

	/** What the meshes get to know about {@link Plain}. */
	private record Look() implements PackLook {
		@Override
		public int mark(BlockState state) {
			return BlockMark.of(7, false, 0);
		}

		@Override
		public int liquidMark(BlockState state) {
			return BlockMark.of(7, true, 0);
		}

		@Override
		public int layer(BlockState state, int layer) {
			return layer;
		}

		@Override
		public float occlusion() {
			return 1;
		}

		@Override
		public boolean everyShadow() {
			return false;
		}

		@Override
		public ShadowLight light() {
			return null;
		}

		@Override
		public boolean isShadow() {
			return false;
		}
	}

	/** Packs count depth from near to far on every version, and from -1 to 1. */
	private static final Matrix4f PROJECTION = new Matrix4f().setPerspective((float) Math.toRadians(70), 1, 1, 1024);

	private final Random random = new Random(8);

	@AfterEach
	void forgetPack() {
		PackSource.last = null;
	}

	/** Nothing is built next to a chunk that is missing. */
	private Place place() {
		var biomes = Place.biomes(random);
		while (true) {
			var place = new Place(random, Place.landscape(random), 0.3, biomes);
			if (Stream.of(place.chunks).allMatch(Objects::nonNull)) {
				return place;
			}
		}
	}

	private static Scene seen(Scene scene) {
		Arrays.fill(scene.since, Scene.NOW - Scene.FADE);
		return scene;
	}

	private static void look(Engine engine, Scene scene) throws InterruptedException {
		do {
			var frustum = new Frustum(scene.view, new Matrix4f().setPerspective((float) Math.toRadians(70), 1, 0.05F, 1024, true));
			frustum.prepare(scene.camera.x, scene.camera.y, scene.camera.z);
			engine.update(scene.camera, frustum, true);
			engine.project(PROJECTION);
			Software.submit();
			Thread.sleep(1);
		} while (!engine.isIdle());
	}

	/**
	 * @param isEarly whether the depth is asked for before the sky
	 * @return how the engine found what to draw
	 */
	private static Terrain.Step draw(Engine engine, Plain plain, GpuTextureView depth, Scene scene, boolean isDepthFirst, boolean isEarly) {
		var terrain = engine.prepare(scene.view, scene.camera, Looks.ATLAS_WIDTH, Looks.atlasHeight, SIZE, SIZE);
		plain.clear();
		PackPainter.know(plain);
		Arrays.fill(PackPainter.TRIALS, EngineTest.decided(isDepthFirst));
		var opaque = new PackPainter.Opaque(plain, engine.terrain, terrain, scene.view, PROJECTION, depth);
		if (isEarly) {
			assertEquals(isDepthFirst, opaque.drawDepth());
			assertEquals(isDepthFirst, IntStream.of(plain.colors()).allMatch(color -> color == 0xFFFF00FF) && plain.depthsDrawn > 0);
		}
		opaque.draw();
		engine.endFrame();
		Software.submit();
		return terrain.step();
	}

	private static GpuTextureView target(GpuDevice device, boolean isDepth) {
		return device.createTextureView(device.createTexture(() -> "target", USES, isDepth ? Software.DEPTH : Software.COLOR, SIZE, SIZE,
				1, 1));
	}

	@Test
	void bothWaysGiveTheSamePicture() throws Exception {
		SharedConstants.tryDetectVersion();
		Bootstrap.bootStrap();
		var device = Software.openGl();
		GL45C.glClipControl(GL20C.GL_LOWER_LEFT, GL45C.GL_NEGATIVE_ONE_TO_ONE);
		PackPainter.introduce();
		var models = Looks.load(true);
		var depth = target(device, true);
		var plain = new Plain(target(device, false), depth);
		var place = place();
		Map<Terrain.Step, Integer> steps = new EnumMap<>(Terrain.Step.class);
		var scene = seen(new Scene(models, random, place, 30));
		var engine = new Engine(place.level, (section, read) -> {
		}, DISTANCE, new MeshStyle(models, true, place.blend, new Look()));
		for (int round = 0; round < 60; round++) {
			engine.terrain.trial = EngineTest.decided(random.nextInt(4) == 0);
			switch (random.nextInt(5)) {
				case 0 -> scene = next(scene, new Scene(models, random, place, 15 + 30 * random.nextDouble()));
				case 1 -> scene = next(scene, scene.moved(random, 1.5, 0.02));
				case 2 -> change(engine, place);
				default -> {
				}
			}
			look(engine, scene);
			var step = draw(engine, plain, depth, scene, true, random.nextBoolean());
			steps.merge(step, 1, Integer::sum);
			int[] colors = plain.colors();
			float[] depths = plain.depths();
			assertTrue(plain.depthsDrawn > 0);
			plain.depthsDrawn = 0;
			// The next picture finds out by itself what is visible
			engine.terrain.trial = EngineTest.decided(false);
			draw(engine, plain, depth, scene, false, random.nextBoolean());
			assertEquals(0, plain.depthsDrawn);
			float[] expectedDepths = plain.depths();
			int[] expectedColors = plain.colors();
			String what = "round " + round + ", " + step + ": ";
			assertEquals("", different(i -> Float.compare(expectedDepths[i], depths[i]) != 0), what + "depth");
			// Of two faces in the same place the last one stays, and what is found first differs between the two pictures
			assertTrue(IntStream.range(0, colors.length).filter(i -> expectedColors[i] != colors[i]).count() <= Scene.MOST_EQUAL,
					what + "colors: " + different(i -> expectedColors[i] != colors[i]));
			long filled = IntStream.range(0, depths.length).filter(i -> depths[i] < 1).count();
			assertTrue(filled > SIZE * SIZE / 30, filled + " pixels");
		}
		assertTrue(steps.keySet().size() >= 3, steps.toString());
		assertEquals(GL11C.GL_NO_ERROR, GL11C.glGetError());
		engine.close();
		scene.close();
	}

	/** What a pack moves is still drawn if it leaves the place that the mesh has it in. See docs/PROOF.md, lemma 8. */
	@Test
	void nothingIsMissingThatThePackMoved() throws Exception {
		SharedConstants.tryDetectVersion();
		Bootstrap.bootStrap();
		var device = Software.openGl();
		GL45C.glClipControl(GL20C.GL_LOWER_LEFT, GL45C.GL_NEGATIVE_ONE_TO_ONE);
		PackPainter.introduce();
		var models = Looks.load(true);
		var depth = target(device, true);
		var color = target(device, false);
		var plain = new Plain(color, depth);
		var everything = new Plain(color, depth);
		everything.reshapes = true;
		var place = place();
		var engine = new Engine(place.level, (section, read) -> {
		}, DISTANCE, new MeshStyle(models, true, place.blend, new Look()));
		float farthest = 0;
		for (int round = 0; round < 12; round++) {
			try (var scene = seen(new Scene(models, random, place, 15 + 30 * random.nextDouble()))) {
				plain.sways = everything.sways = random.nextInt(3) * 0.4F;
				plain.bends = everything.bends = random.nextInt(3) * 0.004F;
				engine.terrain.trial = EngineTest.decided(random.nextBoolean());
				look(engine, scene);
				PackSource.last = new PackSource.Look(plain);
				// The answers of the graphics card take some pictures, and it takes many of them to know how faces are turned
				boolean isLong = round % 4 == 0;
				for (int i = 0; i < (isLong ? 600 : 30); i++) {
					draw(engine, plain, depth, scene, random.nextBoolean(), false);
				}
				var movement = PackPainter.movement(plain);
				String what = "round " + round + ", " + plain.sways + " " + plain.bends + " " + movement.reach(Layer.SOLID) + ": ";
				assertTrue(plain.bends > 0 || movement.reach(Layer.SOLID) <= 0.25F, what);
				farthest = Math.max(farthest, movement.reach(Layer.SOLID));
				assertTrue(!isLong || movement.tilt(Layer.SOLID) < 1, what + movement.tilt(Layer.SOLID));
				draw(engine, plain, depth, scene, false, false);
				float[] depths = plain.depths();
				PackSource.last = new PackSource.Look(everything);
				draw(engine, everything, depth, scene, false, false);
				float[] expected = everything.depths();
				assertEquals("", different(i -> Float.compare(expected[i], depths[i]) != 0), what);
				long filled = IntStream.range(0, depths.length).filter(i -> depths[i] < 1).count();
				assertTrue(filled > SIZE * SIZE / 100, what + filled + " pixels");
			}
		}
		assertTrue(farthest > 2, farthest + " blocks");
		assertEquals(GL11C.GL_NO_ERROR, GL11C.glGetError());
		engine.close();
	}

	private static String different(IntPredicate isOther) {
		int[] pixels = IntStream.range(0, SIZE * SIZE).filter(isOther).toArray();
		return pixels.length == 0 ? "" : pixels.length + " pixels, " + pixels[0] % SIZE + " " + pixels[0] / SIZE + " is the first one";
	}

	private static Scene next(Scene last, Scene next) {
		last.close();
		return seen(next);
	}

	private void change(Engine engine, Place place) {
		for (int i = 0; i < 300; i++) {
			var state = random.nextBoolean() ? Blocks.STONE : random.nextBoolean() ? Blocks.OAK_LEAVES : Blocks.AIR;
			place.chunks[4].getSection(random.nextInt(Place.SECTIONS)).setBlockState(random.nextInt(16), random.nextInt(16),
					random.nextInt(16), state.defaultBlockState());
		}
		for (int i = 0; i < Place.SECTIONS; i++) {
			engine.sectionChanged(place.x, Place.LOWEST + i, place.z, false);
		}
	}
}
