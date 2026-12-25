package de.raindancer118.damascium.preview;

import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.blaze3d.vertex.VertexSorting;
import org.joml.Matrix4f;

/**
 * From where the game looks between two pictures. If drawing ends in the middle because of another mod, the view of that picture would stay
 * there, and everything drawn after it would stand in the wrong place.
 */
record ViewMatrices(Matrix4f view, Matrix4f projection, VertexSorting sorting) {
	/** To be asked before a picture begins, when nobody has put anything on the stack. */
	static ViewMatrices now() {
		return new ViewMatrices(new Matrix4f(RenderSystem.getModelViewStack()), new Matrix4f(RenderSystem.getProjectionMatrix()),
				RenderSystem.getVertexSorting());
	}

	void restore() {
		RenderSystem.getModelViewStack().clear().set(view);
		RenderSystem.applyModelViewMatrix();
		RenderSystem.setProjectionMatrix(projection, sorting);
	}
}
