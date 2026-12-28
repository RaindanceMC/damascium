package de.raindancer118.damascium.engine;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.renderpearl.api.commands.RenderPass;
import com.mojang.renderpearl.api.device.GpuDevice;
import de.raindancer118.damascium.Bare;
import de.raindancer118.damascium.Game;
import de.raindancer118.damascium.Given;
import de.raindancer118.damascium.vulkan.Software;
import java.util.Random;
import java.util.function.BiConsumer;
import net.minecraft.SharedConstants;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.GameRenderer;
import net.minecraft.client.renderer.Lightmap;
import net.minecraft.client.renderer.WeatherEffectRenderer;
import net.minecraft.client.renderer.oit.OitStage;
import net.minecraft.client.renderer.state.level.WeatherRenderState;
import net.minecraft.client.renderer.texture.TextureManager;
import net.minecraft.server.Bootstrap;
import net.minecraft.server.packs.resources.CloseableResourceManager;
import net.minecraft.server.packs.resources.ReloadableResourceManager;
import net.minecraft.util.Mth;
import net.minecraft.world.phys.Vec3;
import org.joml.Matrix4f;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;

/** Rain and snow look as if Minecraft had drawn its whole curtains, which the real {@link WeatherEffectRenderer} writes here. */
class RainTest {
	/** Half of the size of Minecraft's square of columns. */
	private static final int RADIUS = 10;
	/** In what part of the pixels with rain the border of a drop may fall on the other side of the middle of the pixel. */
	private static final double MOST_ROUNDED = 0.005;
	/** What rounding the place in the picture and the fog may do to a colour, of 255. */
	private static final int SAME = 1;
	/** The same for a depth, in steps of a float. */
	private static final int SAME_DEPTH = 8;

	private static GpuDevice device;
	private static Canvas canvas;
	private static CloseableResourceManager files;
	private static Object before;

	@BeforeAll
	static void open() throws Exception {
		SharedConstants.tryDetectVersion();
		Bootstrap.bootStrap();
		device = Software.open();
		Looks.load(true);
		canvas = new Canvas(device);
		files = Given.files();
		var resources = Bare.make(ReloadableResourceManager.class);
		Bare.put(resources, ReloadableResourceManager.class, "resources", files);
		var light = Bare.make(Lightmap.class);
		Bare.put(light, Lightmap.class, "textureView", canvas.lightmap);
		var renderer = Bare.make(GameRenderer.class);
		Bare.put(renderer, GameRenderer.class, "lightmap", light);
		var game = Bare.make(Minecraft.class);
		Bare.put(game, Minecraft.class, "gameRenderer", renderer);
		Bare.put(game, Minecraft.class, "resourceManager", resources);
		Bare.put(game, Minecraft.class, "textureManager", new TextureManager(resources));
		put(game);
		before = device.getLastDebugMessages();
	}

	@AfterAll
	static void close() throws Exception {
		if (files != null) {
			put(null);
			files.close();
		}
	}

	@AfterEach
	void end() {
		Rain.on = true;
		Engine.show(null);
		assertEquals(before, device.getLastDebugMessages());
	}

	private static void put(Minecraft game) throws ReflectiveOperationException {
		var instance = Minecraft.class.getDeclaredField("instance");
		Bare.UNSAFE.putObject(Bare.UNSAFE.staticFieldBase(instance), Bare.UNSAFE.staticFieldOffset(instance), game);
	}

	/** What {@link WeatherEffectRenderer#extractRenderState} finds in a hilly place. */
	private static WeatherRenderState weather(Random random, Vec3 camera, boolean rains, boolean snows) {
		var state = new WeatherRenderState();
		state.intensity = 0.3F + 0.7F * random.nextFloat();
		state.radius = RADIUS;
		int middle = Mth.floor(camera.y);
		for (int z = Mth.floor(camera.z) - RADIUS; z <= Mth.floor(camera.z) + RADIUS; z++) {
			for (int x = Mth.floor(camera.x) - RADIUS; x <= Mth.floor(camera.x) + RADIUS; x++) {
				int ground = middle + random.nextInt(2 * RADIUS) - RADIUS - 2;
				int bottom = Math.max(middle - RADIUS, ground);
				int light = random.nextInt(16) << 4 | random.nextInt(16) << 20;
				boolean isSnow = snows && (!rains || x + z > camera.x + camera.z);
				float across = isSnow ? (float) (random.nextDouble() + 5000 * random.nextGaussian()) * 0.01F : 0;
				float down = isSnow ? (float) (random.nextDouble() - random.nextFloat()) : -random.nextFloat() * 32;
				(isSnow ? state.snowColumns : state.rainColumns)
						.add(new WeatherEffectRenderer.ColumnInstance(x, z, bottom, middle + RADIUS, across, down, light));
			}
		}
		return state;
	}

	private static Canvas.Picture draw(boolean isOit, BiConsumer<RenderPass, OitStage> weather) {
		canvas.passes.weather(isOit, weather);
		return new Canvas.Picture(canvas.read(canvas.color), canvas.read(canvas.depth));
	}

	private static Canvas.Picture draw(WeatherEffectRenderer renderer, WeatherRenderState state, Vec3 camera, boolean isOit) {
		renderer.prepare(camera, state);
		return draw(isOit, (pass, stage) -> renderer.render(state, pass, stage));
	}

	/** In fog, light and with improved transparency, seen from every side. */
	@ParameterizedTest
	@CsvSource({"true,false,false", "false,true,false", "true,true,false", "true,false,true", "false,true,true", "true,true,true"})
	void looksLikeMinecrafts(boolean rains, boolean snows, boolean isOit) {
		var random = new Random(3);
		var engine = Bare.make(Engine.class);
		var projection = new Matrix4f().setPerspective((float) Math.toRadians(70), 1, Game.NEAR_IS_LARGE ? 1024 : 0.05F,
				Game.NEAR_IS_LARGE ? 0.05F : 1024, Game.NEAR_IS_LARGE);
		Bare.put(engine, Engine.class, "projection", projection);
		Engine.show(engine);
		var stack = RenderSystem.getModelViewStack();
		int seen = 0;
		int other = 0;
		try (var renderer = new WeatherEffectRenderer()) {
			for (int round = 0; round < 20; round++) {
				var camera = new Vec3(random.nextGaussian() * 1000, 60 + random.nextDouble() * 20, random.nextGaussian() * 1000);
				var state = weather(random, camera, rains, snows);
				canvas.look(projection, camera);
				stack.pushMatrix();
				stack.identity().rotateX((float) (random.nextDouble() - 0.5) * 2.5F).rotateY(random.nextFloat() * 6.28F);
				Rain.on = false;
				var theirs = draw(renderer, state, camera, isOit);
				assertFalse(Rain.isReady());
				Rain.on = true;
				var ours = draw(renderer, state, camera, isOit);
				assertTrue(Rain.isReady());
				var none = draw(isOit, (pass, stage) -> {});
				stack.popMatrix();
				for (int i = 0; i < theirs.colors().length; i++) {
					seen += theirs.colors()[i] != none.colors()[i] ? 1 : 0;
					other += isSame(theirs.colors()[i], ours.colors()[i]) && Math.abs(theirs.depths()[i] - ours.depths()[i]) <= SAME_DEPTH
							? 0
							: 1;
				}
			}
		}
		assertTrue(seen > 50_000, seen + " pixels with rain");
		assertTrue(other < MOST_ROUNDED * seen, other + " of " + seen + " pixels with rain look different");
	}

	private static boolean isSame(int one, int other) {
		for (int shift = 0; shift < 32; shift += 8) {
			if (Math.abs((one >>> shift & 255) - (other >>> shift & 255)) > SAME) {
				return false;
			}
		}
		return true;
	}
}
