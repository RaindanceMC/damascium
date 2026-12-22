package de.raindancer118.damascium.mixin;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.List;
import org.junit.jupiter.api.Test;

class ChoiceTest {
	@Test
	void leavesToOthersWhatTheyDo() {
		for (var lithium : List.of("lithium", "canary", "radium")) {
			assertTrue(Choice.isDoneByOthers("world.entity.EntityMixin", lithium::equals), lithium);
			assertFalse(Choice.isDoneByOthers("world.tags.TagKeyMixin", lithium::equals), lithium);
		}
		assertTrue(Choice.isDoneByOthers("world.poi.PoiManagerMixin", "c2me"::equals));
		assertTrue(Choice.isDoneByOthers("world.chunk.ServerChunkCacheMixin", "c2me"::equals));
		assertFalse(Choice.isDoneByOthers("world.entity.EntityMixin", "c2me"::equals));
		assertTrue(Choice.isDoneByOthers("world.entity.BlockGetterMixin", "sable"::equals));
		assertFalse(Choice.isDoneByOthers("world.entity.EntityMixin", "sable"::equals));
		assertFalse(Choice.isDoneByOthers("world.entity.EntityMixin", mod -> false));
	}
}
