package de.raindancer118.damascium.quality;

import static org.junit.jupiter.api.Assertions.assertDoesNotThrow;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.mojang.blaze3d.platform.NativeImage;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import com.mojang.renderpearl.api.buffers.GpuBufferSlice;
import de.raindancer118.damascium.Bare;
import de.raindancer118.damascium.Given;
import de.raindancer118.damascium.Lately;
import de.raindancer118.damascium.PlainTint;
import de.raindancer118.damascium.Settings;
import it.unimi.dsi.fastutil.ints.Int2ObjectOpenHashMap;
import java.lang.reflect.Proxy;
import java.util.ArrayDeque;
import java.util.List;
import java.util.Optional;
import net.minecraft.SharedConstants;
import net.minecraft.client.Camera;
import net.minecraft.client.gui.components.toasts.AdvancementToast;
import net.minecraft.client.gui.components.toasts.RecipeToast;
import net.minecraft.client.gui.components.toasts.SystemToast;
import net.minecraft.client.gui.components.toasts.Toast;
import net.minecraft.client.gui.components.toasts.ToastManager;
import net.minecraft.client.gui.components.toasts.TutorialToast;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.particle.ParticleEngine;
import net.minecraft.client.player.RemotePlayer;
import net.minecraft.client.renderer.BiomeColors;
import net.minecraft.client.renderer.LevelRenderer;
import net.minecraft.client.renderer.SkyRenderer;
import net.minecraft.client.renderer.SubmitNodeCollector;
import net.minecraft.client.renderer.block.MovingBlockRenderState;
import net.minecraft.client.renderer.blockentity.BeaconRenderer;
import net.minecraft.client.renderer.blockentity.ChestRenderer;
import net.minecraft.client.renderer.blockentity.EnchantTableRenderer;
import net.minecraft.client.renderer.blockentity.PistonHeadRenderer;
import net.minecraft.client.renderer.blockentity.state.BeaconRenderState;
import net.minecraft.client.renderer.blockentity.state.ChestRenderState;
import net.minecraft.client.renderer.blockentity.state.EnchantTableRenderState;
import net.minecraft.client.renderer.blockentity.state.PistonHeadRenderState;
import net.minecraft.client.renderer.entity.EntityRenderDispatcher;
import net.minecraft.client.renderer.entity.EntityRenderer;
import net.minecraft.client.renderer.state.level.LevelRenderState;
import net.minecraft.client.renderer.texture.SpriteContents;
import net.minecraft.client.resources.metadata.animation.AnimationMetadataSection;
import net.minecraft.client.resources.metadata.animation.FrameSize;
import net.minecraft.core.BlockPos;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.resources.Identifier;
import net.minecraft.server.Bootstrap;
import net.minecraft.world.attribute.EnvironmentAttributes;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.decoration.ItemFrame;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.level.biome.Biome;
import net.minecraft.world.level.biome.BiomeGenerationSettings;
import net.minecraft.world.level.biome.BiomeSpecialEffects;
import net.minecraft.world.level.biome.MobSpawnSettings;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.entity.ChestBlockEntity;
import net.minecraft.world.level.dimension.DimensionType;
import net.minecraft.world.phys.Vec3;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.function.Executable;

/** What can be left out of the picture is there at first and gone when it is switched off. */
@SuppressWarnings("removal")
class DetailTest {
	private final Settings settings = Settings.get();

	@BeforeAll
	static void minecraft() {
		SharedConstants.tryDetectVersion();
		Bootstrap.bootStrap();
	}

	@AfterEach
	void defaults() throws IllegalAccessException {
		for (var field : Settings.class.getFields()) {
			if (field.getType() == boolean.class) {
				field.setBoolean(settings, !List
						.of("titleScreen", "worldScreens", "prepareShaders", "coordinates", "calmDebug", "instantSneak", "adaptiveSync")
						.contains(field.getName()));
			}
		}
		settings.beaconHeight = 0;
		settings.christmasChests = 0;
		settings.hiddenParticles = "";
	}

	/** Whatever needs the game fails without one, so a call that gets that far throws. */
	private static void isDrawn(boolean isDrawn, Executable draw) {
		if (isDrawn) {
			assertThrows(RuntimeException.class, draw);
		} else {
			assertDoesNotThrow(draw);
		}
	}

	@Test
	void sunMoonAndStars() throws ReflectiveOperationException {
		var sky = Bare.make(SkyRenderer.class);
		Executable draw = () -> Calls.sunMoonAndStars(sky);
		settings.sun = settings.moon = settings.stars = false;
		isDrawn(false, draw);
		settings.sun = true;
		isDrawn(true, draw);
		settings.sun = false;
		settings.moon = true;
		isDrawn(true, draw);
		settings.moon = false;
		settings.stars = true;
		isDrawn(true, draw);
	}

	@Test
	void theSky() throws Throwable {
		var renderer = Bare.make(LevelRenderer.class);
		var state = new LevelRenderState();
		state.skyRenderState.skybox = DimensionType.Skybox.OVERWORLD;
		Bare.put(renderer, LevelRenderer.class, "levelRenderState", state);
		Bare.put(renderer, LevelRenderer.class, "skyRenderer", Bare.make(SkyRenderer.class));
		isDrawn(true, () -> Calls.sky(renderer, state));
		settings.sky = false;
		isDrawn(false, () -> Calls.sky(renderer, state));
	}

	@Test
	void theSkyHasTheColorOfTheDimension() throws Throwable {
		var red = Given.color(0xFF0000);
		var blue = Given.color(0x0000FF);
		var biome = new Biome.BiomeBuilder().hasPrecipitation(false).temperature(1).downfall(0)
				.specialEffects(new BiomeSpecialEffects.Builder().waterColor(0).build())
				.mobSpawnSettings(MobSpawnSettings.EMPTY).generationSettings(BiomeGenerationSettings.EMPTY)
				.setAttribute(EnvironmentAttributes.SKY_COLOR, red).setAttribute(EnvironmentAttributes.FOG_COLOR, red).build();
		for (var attribute : List.of(EnvironmentAttributes.SKY_COLOR, EnvironmentAttributes.FOG_COLOR)) {
			settings.skyColors = true;
			assertEquals(red, Layer.apply(attribute, blue, biome));
			settings.skyColors = false;
			assertEquals(attribute == EnvironmentAttributes.SKY_COLOR ? blue : red, Layer.apply(attribute, blue, biome));
		}
	}

	@Test
	void plantsHaveOneColor() throws ReflectiveOperationException {
		var level = Bare.make(ClientLevel.class);
		var moving = new MovingBlockRenderState();
		assertEquals(-1, moving.getBlockTint(BlockPos.ZERO, BiomeColors.FOLIAGE_COLOR_RESOLVER));
		isDrawn(true, () -> level.getBlockTint(BlockPos.ZERO, BiomeColors.WATER_COLOR_RESOLVER));
		settings.biomeColors = false;
		for (var resolver : List.of(BiomeColors.GRASS_COLOR_RESOLVER, BiomeColors.FOLIAGE_COLOR_RESOLVER,
				BiomeColors.DRY_FOLIAGE_COLOR_RESOLVER, BiomeColors.WATER_COLOR_RESOLVER)) {
			assertEquals(PlainTint.of(resolver), level.getBlockTint(BlockPos.ZERO, resolver));
			assertEquals(PlainTint.of(resolver), moving.getBlockTint(BlockPos.ZERO, resolver));
		}
		assertEquals(-1, PlainTint.of((biome, x, z) -> 5), "Only the mod knows it");
	}

	@Test
	void beamsEndWhereTheyShould() {
		var state = new BeaconRenderState();
		state.sections = List.of(new BeaconRenderState.Section(-1, 10), new BeaconRenderState.Section(-1, 20),
				new BeaconRenderState.Section(-1, 5));
		assertEquals(30 + 2048, top(state));
		settings.beaconHeight = 32;
		assertEquals(32, top(state));
		settings.beaconHeight = 16;
		assertEquals(16, top(state));
		settings.beaconBeams = false;
		assertEquals(0, top(state));
	}

	private static float top(BeaconRenderState state) {
		var top = new float[1];
		var corners = (VertexConsumer) Proxy.newProxyInstance(DetailTest.class.getClassLoader(), new Class<?>[] {VertexConsumer.class},
				(corner, method, values) -> {
					if (method.getName().equals("addVertex")) {
						top[0] = Math.max(top[0], (float) values[2]);
					}
					return corner;
				});
		var pose = new PoseStack();
		var collector = (SubmitNodeCollector) Proxy.newProxyInstance(DetailTest.class.getClassLoader(),
				new Class<?>[] {SubmitNodeCollector.class}, (self, method, values) -> {
					assertEquals("submitCustomGeometry", method.getName());
					((SubmitNodeCollector.CustomGeometryRenderer) values[2]).render(pose.last(), corners);
					return null;
				});
		new BeaconRenderer<>().submit(state, pose, collector, null);
		return top[0];
	}

	@Test
	void chestsAsPresents() throws ReflectiveOperationException {
		boolean isChristmas = ChestRenderer.xmasTextures();
		var renderer = Bare.make(ChestRenderer.class);
		Bare.UNSAFE.putBoolean(renderer, Bare.UNSAFE.objectFieldOffset(ChestRenderer.class.getDeclaredField("xmasTextures")), isChristmas);
		assertEquals(isChristmas, isPresent(renderer));
		settings.christmasChests = 1;
		assertTrue(isPresent(renderer));
		settings.christmasChests = 2;
		assertFalse(isPresent(renderer));
	}

	@SuppressWarnings("unchecked")
	private static boolean isPresent(ChestRenderer<?> renderer) {
		var state = new ChestRenderState();
		var chest = new ChestBlockEntity(BlockPos.ZERO, Blocks.CHEST.defaultBlockState());
		((ChestRenderer<ChestBlockEntity>) renderer).extractRenderState(chest, state, 0, Vec3.ZERO, null);
		return state.material == ChestRenderState.ChestMaterialType.CHRISTMAS;
	}

	@Test
	void booksAndPistons() throws ReflectiveOperationException {
		var books = Bare.make(EnchantTableRenderer.class);
		isDrawn(true, () -> books.submit(new EnchantTableRenderState(), null, null, null));
		settings.enchantingBooks = false;
		isDrawn(false, () -> books.submit(new EnchantTableRenderState(), null, null, null));
		var piston = new PistonHeadRenderState();
		piston.block = new MovingBlockRenderState();
		isDrawn(true, () -> new PistonHeadRenderer().submit(piston, null, null, null));
		settings.movingPistons = false;
		isDrawn(false, () -> new PistonHeadRenderer().submit(piston, null, null, null));
	}

	@Test
	void names() throws ReflectiveOperationException {
		assertTrue(hasName(RemotePlayer.class) && hasName(ItemFrame.class) && hasName(ItemEntity.class));
		settings.playerNames = false;
		assertFalse(hasName(RemotePlayer.class));
		assertTrue(hasName(ItemFrame.class) && hasName(ItemEntity.class));
		settings.itemFrameNames = false;
		assertFalse(hasName(ItemFrame.class));
		assertTrue(hasName(ItemEntity.class));
	}

	private static boolean hasName(Class<? extends Entity> type) throws ReflectiveOperationException {
		var entity = Bare.make(type);
		// Close enough for a name and too far for the score below it
		Bare.put(entity, Entity.class, "position", new Vec3(20, 0, 0));
		var camera = Bare.make(Camera.class);
		Bare.put(camera, Camera.class, "position", Vec3.ZERO);
		var dispatcher = Bare.make(EntityRenderDispatcher.class);
		Bare.put(dispatcher, EntityRenderDispatcher.class, "camera", camera);
		var renderer = Bare.make(Named.class);
		Bare.put(renderer, EntityRenderer.class, "entityRenderDispatcher", dispatcher);
		return renderer.names(entity);
	}

	@Test
	void particlesByKind() throws ReflectiveOperationException {
		var engine = new ParticleEngine(null, null);
		isDrawn(true, () -> engine.createParticle(ParticleTypes.FLAME, 0, 0, 0, 0, 0, 0));
		settings.hiddenParticles = "minecraft:flame";
		assertNull(engine.createParticle(ParticleTypes.FLAME, 0, 0, 0, 0, 0, 0));
		isDrawn(true, () -> engine.createParticle(ParticleTypes.SMOKE, 0, 0, 0, 0, 0, 0));
	}

	@Test
	void particlesOfBlocks() throws ReflectiveOperationException {
		var level = Bare.make(ClientLevel.class);
		var stone = Blocks.STONE.defaultBlockState();
		isDrawn(true, () -> level.addDestroyBlockEffect(null, stone));
		settings.brokenBlocks = false;
		isDrawn(false, () -> level.addDestroyBlockEffect(null, stone));
		isDrawn(true, () -> Calls.breaking(level, stone));
		settings.breakingBlocks = false;
		isDrawn(false, () -> Calls.breaking(level, stone));
	}

	@Test
	void notes() throws ReflectiveOperationException {
		settings.advancementNotes = false;
		assertEquals(3, queued());
		settings.recipeNotes = false;
		assertEquals(2, queued());
		settings.systemNotes = false;
		assertEquals(1, queued());
		settings.tutorialNotes = false;
		assertEquals(0, queued());
	}

	private static int queued() throws ReflectiveOperationException {
		var manager = Bare.make(ToastManager.class);
		var queue = new ArrayDeque<Toast>();
		Bare.put(manager, ToastManager.class, "queued", queue);
		for (var type : List.of(AdvancementToast.class, RecipeToast.class, SystemToast.class, TutorialToast.class)) {
			manager.addToast(Bare.make(type));
		}
		return queue.size();
	}

	@Test
	void sneakingAtOnce() throws ReflectiveOperationException {
		var entity = Bare.make(ItemEntity.class);
		Bare.UNSAFE.putFloat(entity, Bare.UNSAFE.objectFieldOffset(Entity.class.getDeclaredField("eyeHeight")), 1.25F);
		var camera = Lately.watching(entity);
		var eyes = List.of(Bare.UNSAFE.objectFieldOffset(Camera.class.getDeclaredField("eyeHeight")),
				Bare.UNSAFE.objectFieldOffset(Camera.class.getDeclaredField("eyeHeightOld")));
		camera.tick();
		eyes.forEach(at -> assertNotEquals(1.25F, Bare.UNSAFE.getFloat(camera, at)));
		settings.instantSneak = true;
		camera.tick();
		eyes.forEach(at -> assertEquals(1.25F, Bare.UNSAFE.getFloat(camera, at)));
	}

	/** Minecraft fills the atlas with the first pictures of all of them before anything ticks. */
	@Test
	void texturesRestAfterTheirFirstPicture() throws ReflectiveOperationException {
		settings.movingWater = false;
		var water = animation("block/water_still");
		var lava = animation("block/lava_still");
		assertTrue(water.needsToDraw() && lava.needsToDraw());
		water.tick();
		lava.tick();
		assertFalse(water.needsToDraw());
		assertTrue(lava.needsToDraw());
		settings.movingWater = true;
		water.tick();
		assertTrue(water.needsToDraw());
	}

	private static SpriteContents.AnimationState animation(String name) throws ReflectiveOperationException {
		var metadata = new AnimationMetadataSection(Optional.empty(), Optional.of(1), Optional.of(1), 1, true);
		var sprite = new SpriteContents(Identifier.withDefaultNamespace(name), new FrameSize(1, 1), new NativeImage(1, 2, true),
				Optional.of(metadata), List.of(), Optional.empty());
		var texture = SpriteContents.class.getDeclaredField("animatedTexture");
		texture.setAccessible(true);
		assertNotNull(texture.get(sprite));
		var constructor = SpriteContents.AnimationState.class.getDeclaredConstructors()[0];
		constructor.setAccessible(true);
		return (SpriteContents.AnimationState) constructor.newInstance(sprite, texture.get(sprite), new Int2ObjectOpenHashMap<>(),
				new GpuBufferSlice[0]);
	}
}
