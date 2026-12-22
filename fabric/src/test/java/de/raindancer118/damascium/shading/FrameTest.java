package de.raindancer118.damascium.shading;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertTrue;

import de.raindancer118.damascium.shaders.RenderStage;
import org.junit.jupiter.api.Test;

class FrameTest {
	/** All of these run for every entity, item or picture, whether there is a pack or not. */
	@Test
	void nothingHappensWithoutAPack() {
		int stamp = Marks.stamp;
		Frame.begin(0, null, null, null);
		Frame.beforeSky();
		Frame.stage(RenderStage.ENTITIES);
		Frame.earlyParticles(null);
		Frame.entity((net.minecraft.world.entity.Entity) null);
		Frame.restore(7);
		Frame.noEntity();
		Frame.item(null);
		Frame.noTrim(7);
		Frame.noItem();
		Frame.beforeTranslucent();
		assertTrue(Frame.lateParticles());
		assertTrue(Frame.draws(null));
		assertFalse(Frame.draw(null, null, null, null, null));
		Frame.end();
		assertFalse(Frame.isDrawing());
		assertEquals(stamp, Marks.stamp);
	}

	@Test
	void aBrokenPictureLeavesNoMarksBehind() {
		Marks.entity(7);
		Marks.blockEntity(8);
		Marks.item(9);
		Marks.stage(RenderStage.ENTITIES);
		Marks.forget();
		assertEquals(0, Marks.entity + Marks.blockEntity + Marks.item);
		assertSame(RenderStage.NONE, Marks.stage);
	}
}
