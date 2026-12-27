package de.raindancer118.damascium.quality;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;

import com.mojang.blaze3d.vertex.PoseStack;
import de.raindancer118.damascium.Bare;
import de.raindancer118.damascium.Given;
import de.raindancer118.damascium.Lately;
import de.raindancer118.damascium.Settings;
import java.util.Map;
import net.minecraft.SharedConstants;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.particle.NoRenderParticle;
import net.minecraft.client.particle.ParticleEngine;
import net.minecraft.client.player.RemotePlayer;
import net.minecraft.client.renderer.SubmitNodeCollector;
import net.minecraft.client.renderer.WeatherEffectRenderer;
import net.minecraft.client.renderer.blockentity.BlockEntityRenderDispatcher;
import net.minecraft.client.renderer.blockentity.BlockEntityRenderer;
import net.minecraft.client.renderer.blockentity.state.BlockEntityRenderState;
import net.minecraft.client.renderer.feature.ModelFeatureRenderer;
import net.minecraft.client.renderer.state.level.CameraRenderState;
import net.minecraft.client.renderer.state.level.WeatherRenderState;
import net.minecraft.core.BlockPos;
import net.minecraft.server.Bootstrap;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.decoration.ArmorStand;
import net.minecraft.world.entity.decoration.ItemFrame;
import net.minecraft.world.entity.decoration.painting.Painting;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.level.block.entity.BannerBlockEntity;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

/** The settings that cost quality do what they say, and nothing at their defaults. */
@SuppressWarnings("removal")
class QualityTest {
	private final Settings settings = Settings.get();

	@BeforeAll
	static void minecraft() {
		SharedConstants.tryDetectVersion();
		Bootstrap.bootStrap();
	}

	@AfterEach
	void defaults() {
		settings.nearbyThings = 100;
		settings.itemFrames = settings.paintings = settings.armorStands = settings.rain = settings.anyParticles = true;
	}

	/** One block large, at 0 0 0. */
	private static Entity entity(Class<? extends Entity> type) throws ReflectiveOperationException {
		var entity = Bare.make(type);
		Bare.put(entity, Entity.class, "position", Vec3.ZERO);
		Bare.put(entity, Entity.class, "bb", new AABB(0, 0, 0, 1, 1, 1));
		return entity;
	}

	@Test
	void entitiesDisappearEarlierButNotPlayers() throws ReflectiveOperationException {
		var item = entity(ItemEntity.class);
		var player = entity(RemotePlayer.class);
		assertEquals(true, item.shouldRender(63, 0, 0));
		assertEquals(false, item.shouldRender(65, 0, 0));
		settings.nearbyThings = 50;
		assertEquals(true, item.shouldRender(31, 0, 0));
		assertEquals(false, item.shouldRender(33, 0, 0));
		assertEquals(true, player.shouldRender(63, 0, 0));
	}

	@Test
	void paintingsAreGone() throws ReflectiveOperationException {
		var painting = entity(Painting.class);
		assertEquals(true, painting.shouldRender(5, 0, 0));
		settings.paintings = false;
		assertEquals(false, painting.shouldRender(5, 0, 0));
		assertEquals(true, entity(ItemEntity.class).shouldRender(5, 0, 0));
		assertEquals(true, entity(ItemFrame.class).shouldRender(5, 0, 0));
		assertEquals(true, entity(ArmorStand.class).shouldRender(5, 0, 0));
		settings.itemFrames = settings.armorStands = false;
		assertEquals(false, entity(ItemFrame.class).shouldRender(5, 0, 0));
		assertEquals(false, entity(ArmorStand.class).shouldRender(5, 0, 0));
	}

	@Test
	void noParticles() {
		var engine = new ParticleEngine(null, null);
		engine.add(new Unseen());
		engine.tick();
		assertEquals("1", count(engine));
		settings.anyParticles = false;
		engine.add(new Unseen());
		engine.tick();
		assertEquals("1", count(engine));
	}

	/** Behind the ones of each kind, which 26.1 does not tell. */
	private static String count(ParticleEngine engine) {
		return engine.countParticles().replaceFirst(".*T ", "");
	}

	@Test
	void noRain() throws ReflectiveOperationException {
		var renderer = Bare.make(WeatherEffectRenderer.class);
		var state = new WeatherRenderState();
		settings.rain = false;
		Given.rain(renderer, state);
		assertEquals(0, state.intensity);
		settings.rain = true;
		assertThrows(NullPointerException.class, () -> Given.rain(renderer, state), "It has to ask the level again");
	}

	@Test
	void blockEntitiesDisappearEarlierButNotBeams() throws ReflectiveOperationException {
		assertEquals(63, reach(false));
		assertEquals(63, reach(true));
		settings.nearbyThings = 25;
		assertEquals(15, reach(false));
		assertEquals(63, reach(true));
	}

	/** They are in the list of the level and in their section. */
	@Test
	void beamsAreNotDrawnTwice() {
		var banner = banner();
		var dispatcher = dispatcher(banner, true);
		Lately.look(dispatcher, Vec3.ZERO);
		assertNotNull(Given.extract(dispatcher, banner, true));
		assertNull(Given.extract(dispatcher, banner, false));
	}

	private static BlockEntity banner() {
		var banner = new BannerBlockEntity(BlockPos.ZERO, Given.banner().defaultBlockState());
		banner.setLevel(Bare.make(ClientLevel.class));
		return banner;
	}

	private static BlockEntityRenderDispatcher dispatcher(BlockEntity block, boolean beam) {
		var dispatcher = Bare.make(BlockEntityRenderDispatcher.class);
		Bare.put(dispatcher, BlockEntityRenderDispatcher.class, "renderers", Map.of(block.getType(), new Renderer(beam)));
		return dispatcher;
	}

	/** @return the largest whole distance at which a banner is drawn */
	private static int reach(boolean beam) {
		var banner = banner();
		var dispatcher = dispatcher(banner, beam);
		int last = -1;
		for (int distance = 0; distance < 100; distance++) {
			Lately.look(dispatcher, new Vec3(0.5 + distance, 0.5, 0.5));
			if (Given.extract(dispatcher, banner, beam) != null) {
				assertEquals(distance - 1, last);
				last = distance;
			}
		}
		return last;
	}

	private record Renderer(boolean shouldRenderOffScreen) implements BlockEntityRenderer<BlockEntity, BlockEntityRenderState> {
		@Override
		public BlockEntityRenderState createRenderState() {
			return new BlockEntityRenderState();
		}

		@Override
		public void extractRenderState(BlockEntity block, BlockEntityRenderState state, float partialTicks, Vec3 camera,
				ModelFeatureRenderer.CrumblingOverlay cracks) {}

		@Override
		public void submit(BlockEntityRenderState state, PoseStack pose, SubmitNodeCollector collector, CameraRenderState camera) {}
	}

	private static final class Unseen extends NoRenderParticle {
		Unseen() {
			super(null, 0, 0, 0);
		}
	}
}
