package de.raindancer118.damascium;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import de.raindancer118.damascium.mixin.Choice;
import java.util.List;
import org.junit.jupiter.api.Test;

/** Not in the package of what it tests, nothing but mixins may be loaded from there. */
class ChoiceTest {
	@Test
	void leavesToOthersWhatTheyDo() {
		for (var lithium : List.of("lithium", "canary", "radium")) {
			assertTrue(Choice.isDoneByOthers("world.entity.EntityMixin", lithium::equals), lithium);
			assertFalse(Choice.isDoneByOthers("world.tags.TagKeyMixin", lithium::equals), lithium);
		}
		for (var renderer : List.of("sodium", "iris", "vulkanmod")) {
			assertTrue(Choice.isDoneByOthers("render.LevelRendererMixin", renderer::equals), renderer);
			assertTrue(Choice.isDoneByOthers("horizon.LevelRendererMixin", renderer::equals), renderer);
			assertFalse(Choice.isDoneByOthers("horizon.ServerLevelMixin", renderer::equals), renderer);
			assertFalse(Choice.isDoneByOthers("world.entity.EntityMixin", renderer::equals), renderer);
		}
		assertTrue(Choice.isDoneByOthers("world.poi.PoiManagerMixin", "c2me"::equals));
		assertTrue(Choice.isDoneByOthers("world.chunk.ServerChunkCacheMixin", "c2me"::equals));
		assertTrue(Choice.isDoneByOthers("world.ticking.ChunkMapMixin", "c2me"::equals));
		assertTrue(Choice.isDoneByOthers("world.idle.MinecraftServerMixin", "c2me"::equals));
		assertFalse(Choice.isDoneByOthers("world.spawn.PlayerMapMixin", "c2me"::equals));
		assertFalse(Choice.isDoneByOthers("world.entity.EntityMixin", "c2me"::equals));
		assertTrue(Choice.isDoneByOthers("sending.ConnectionMixin", "vmp"::equals));
		assertFalse(Choice.isDoneByOthers("sending.CompressionEncoderMixin", "vmp"::equals));
		assertTrue(Choice.isDoneByOthers("shading.ParticleEngineMixin", "asyncparticles"::equals));
		assertFalse(Choice.isDoneByOthers("effects.ParticleEngineMixin", "asyncparticles"::equals));
		assertTrue(Choice.isDoneByOthers("world.entity.BlockGetterMixin", "sable"::equals));
		assertFalse(Choice.isDoneByOthers("world.entity.EntityMixin", "sable"::equals));
		assertFalse(Choice.isDoneByOthers("world.entity.EntityMixin", mod -> false));
	}

	@Test
	void leavesOutWhatHooksIntoModsThatAreMissing() {
		assertTrue(Choice.isThere("net.minecraft.client.Minecraft"));
		assertTrue(Choice.isThere("com.google.gson.Gson"));
		assertFalse(Choice.isThere("org.example.mod.Missing"));
	}
}
