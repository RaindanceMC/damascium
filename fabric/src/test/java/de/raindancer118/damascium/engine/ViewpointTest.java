package de.raindancer118.damascium.engine;

import static org.junit.jupiter.api.Assertions.assertEquals;

import net.minecraft.world.phys.Vec3;
import org.joml.Matrix4f;
import org.joml.Vector2f;
import org.joml.Vector4f;
import org.junit.jupiter.api.Test;

class ViewpointTest {
	private static final Matrix4f VIEW = new Matrix4f().rotateX(0.3F).rotateY(2);
	private static final Matrix4f PROJECTION = new Matrix4f().perspective(1.2F, 16F / 9, 0.05F, 1000);

	/** What a shader pack does: gl_Position.xy += shift * gl_Position.w. */
	@Test
	void theShiftComesLast() {
		var plain = new Viewpoint(VIEW, PROJECTION, Vec3.ZERO).viewProjection(new Matrix4f());
		var shifted = new Viewpoint(VIEW, PROJECTION, Vec3.ZERO, new Vector2f(0.01F, -0.02F)).copy().viewProjection(new Matrix4f());
		var place = new Vector4f(3, -2, 40, 1);
		var expected = plain.transform(place, new Vector4f());
		expected.add(0.01F * expected.w, -0.02F * expected.w, 0, 0);
		var got = shifted.transform(place, new Vector4f());
		for (int i = 0; i < 4; i++) {
			assertEquals(expected.get(i), got.get(i), 1e-5F);
		}
	}

	@Test
	void withoutAShiftNothingChanges() {
		var plain = new Viewpoint(VIEW, PROJECTION, Vec3.ZERO, null).viewProjection(new Matrix4f());
		assertEquals(PROJECTION.mul(VIEW, new Matrix4f()), plain);
	}
}
