package de.raindancer118.damascium.shading;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertTrue;

import de.raindancer118.damascium.shaders.RenderStage;
import net.minecraft.world.entity.Entity;
import org.junit.jupiter.api.Test;

class FrameTest {
	/** All of these run for every entity, item or picture, whether there is a pack or not. */
	@Test
	void nothingHappensWithoutAPack() {
		int stamp = VertexMarks.stamp;
		Frame.begin(0, null, null, null);
		Frame.stage(RenderStage.ENTITIES);
		Frame.earlyParticles(null);
		Frame.entity((Entity) null);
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
		assertEquals(stamp, VertexMarks.stamp);
	}

	@Test
	void aBrokenPictureLeavesNoMarksBehind() {
		VertexMarks.entity(7);
		VertexMarks.blockEntity(8);
		VertexMarks.item(9);
		VertexMarks.stage(RenderStage.ENTITIES);
		VertexMarks.forget();
		assertEquals(0, VertexMarks.entity + VertexMarks.blockEntity + VertexMarks.item);
		assertSame(RenderStage.NONE, VertexMarks.stage);
	}
}
