package de.raindancer118.damascium.card;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotSame;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.mojang.blaze3d.pipeline.RenderTarget;
import com.mojang.renderpearl.api.device.BackendCreationException;
import de.raindancer118.damascium.vulkan.Software;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

class LateTargetTest {
	private static final int WIDTH = 640;
	private static final int HEIGHT = 480;

	@BeforeAll
	static void open() throws BackendCreationException {
		Software.open();
	}

	/** What there is without asking for it. */
	private static Object picture(RenderTarget target) throws ReflectiveOperationException {
		var field = RenderTarget.class.getDeclaredField("colorTexture");
		field.setAccessible(true);
		return field.get(target);
	}

	@Test
	void takesNothingUntilSomebodyAsks() throws ReflectiveOperationException {
		var target = new LateTarget("late", WIDTH, HEIGHT, false);
		assertNull(picture(target));
		assertEquals(WIDTH, target.width);
		assertEquals(HEIGHT, target.height);

		var picture = target.getColorTexture();
		assertSame(picture, picture(target));
		assertSame(picture, target.getColorTexture());
		assertEquals(WIDTH, picture.getWidth(0));
		assertEquals(HEIGHT, picture.getHeight(0));
		assertNull(target.getDepthTexture());
		target.destroyBuffers();
	}

	@Test
	void bringsNothingIfNobodyAsked() {
		long before = Software.taken();
		new LateTarget("late", WIDTH, HEIGHT, false).blitAndBlendToTexture(null);
		assertEquals(before, Software.taken());
	}

	@Test
	void followsTheWindow() {
		var target = new LateTarget("late", WIDTH, HEIGHT, true);
		var first = target.getDepthTexture();
		target.resize(HEIGHT, WIDTH);
		assertTrue(first.isClosed());
		assertEquals(HEIGHT, target.width);
		assertNotSame(first, target.getDepthTexture());
		assertEquals(HEIGHT, target.getDepthTextureView().texture().getWidth(0));

		// Like Minecraft's own, it stays away once it is closed
		target.destroyBuffers();
		assertNull(target.getDepthTexture());
		assertNull(target.getDepthTextureView());
	}
}
