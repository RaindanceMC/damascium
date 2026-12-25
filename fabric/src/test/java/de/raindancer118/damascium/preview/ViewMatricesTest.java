package de.raindancer118.damascium.preview;

import static org.junit.jupiter.api.Assertions.assertEquals;

import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.blaze3d.vertex.VertexSorting;
import org.joml.Matrix4f;
import org.junit.jupiter.api.Test;

class ViewMatricesTest {
	@Test
	void aPictureThatEndsInTheMiddleLeavesNoViewBehind() {
		if (!RenderSystem.isOnRenderThread()) {
			RenderSystem.initRenderThread();
		}
		var stack = RenderSystem.getModelViewStack();
		var view = new Matrix4f(stack);
		var projection = new Matrix4f(RenderSystem.getProjectionMatrix());
		var before = ViewMatrices.now();
		stack.pushMatrix().rotateY(2);
		stack.pushMatrix().translate(1, 2, 3);
		RenderSystem.setProjectionMatrix(new Matrix4f().scale(5), VertexSorting.ORTHOGRAPHIC_Z);
		before.restore();
		assertEquals(view, new Matrix4f(stack));
		assertEquals(view, RenderSystem.getModelViewMatrix());
		assertEquals(projection, RenderSystem.getProjectionMatrix());
		for (int i = 0; i < 15; i++) {
			stack.pushMatrix();
		}
		stack.clear();
	}
}
