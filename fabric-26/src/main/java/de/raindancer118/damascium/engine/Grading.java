package de.raindancer118.damascium.engine;

import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.renderpearl.api.pipeline.BlendFunction;
import de.raindancer118.damascium.Settings;
import de.raindancer118.damascium.engine.ScreenPass.Read;
import net.minecraft.client.Minecraft;

/** What a finished picture of the world gets without a shader pack: livelier colors, and light that shines out of what is bright. */
public final class Grading {
	/** Each has half the width of the one before, the first a quarter of the window's. */
	private static final int SIZES = 4;
	private static final int FIRST = 4;

	private static final Sheet[] LIGHTS = new Sheet[SIZES];
	private static ScreenPass gather;
	private static ScreenPass shrink;
	private static ScreenPass spread;
	private static ScreenPass grade;
	/** The picture as it was, because no shader may read what it draws to. */
	private static Sheet copy;

	private Grading() {}

	/** Looks for what shines, as long as the depth of the world is there. */
	public static void gather() {
		var numbers = Mood.numbers();
		if (Settings.get().bloom == 0 || numbers == null) {
			return;
		}
		if (gather == null) {
			gather = new ScreenPass(ScreenPass.COVER, "gather", null, Sheet.LIGHT, "Picture", "Depth");
			shrink = new ScreenPass(ScreenPass.COVER, "shrink", null, Sheet.LIGHT, "Picture");
			spread = new ScreenPass(ScreenPass.COVER, "spread", BlendFunction.ADDITIVE, Sheet.LIGHT, "Picture");
		}
		var world = Minecraft.getInstance().gameRenderer.mainRenderTarget();
		makeRoom(world.width, world.height);
		gather.draw(LIGHTS[0].view, numbers, Read.smooth(world.getColorTextureView()), Read.exact(world.getDepthTextureView()));
		for (int i = 1; i < SIZES; i++) {
			shrink.draw(LIGHTS[i].view, numbers, Read.smooth(LIGHTS[i - 1].view));
		}
		for (int i = SIZES - 1; i > 0; i--) {
			spread.draw(LIGHTS[i - 1].view, numbers, Read.smooth(LIGHTS[i].view));
		}
	}

	/** When only the interface is missing. */
	public static void finish() {
		var numbers = Mood.numbers();
		if (Settings.get().bloom == 0 && Settings.get().vividness == 0 || numbers == null) {
			return;
		}
		var world = Minecraft.getInstance().gameRenderer.mainRenderTarget();
		var picture = world.getColorTexture();
		if (grade == null) {
			grade = new ScreenPass(ScreenPass.COVER, "grade", null, picture.getFormat(), "Picture", "Light");
		}
		if (!Sheet.fits(copy, world.width, world.height)) {
			if (copy != null) {
				copy.close();
			}
			copy = new Sheet("Damascium copy", picture.getFormat(), world.width, world.height);
		}
		RenderSystem.getDevice().createCommandEncoder().copyTextureToTexture(picture, copy.texture, 0, 0, 0, 0, 0, world.width,
				world.height);
		grade.draw(world.getColorTextureView(), numbers, Read.exact(copy.view),
				Read.smooth(LIGHTS[0] == null ? copy.view : LIGHTS[0].view));
	}

	private static void makeRoom(int width, int height) {
		int w = Math.max(width / FIRST, 1);
		int h = Math.max(height / FIRST, 1);
		if (Sheet.fits(LIGHTS[0], w, h)) {
			return;
		}
		for (int i = 0; i < SIZES; i++) {
			if (LIGHTS[i] != null) {
				LIGHTS[i].close();
			}
			LIGHTS[i] = new Sheet("Damascium light", Sheet.LIGHT, Math.max(w >> i, 1), Math.max(h >> i, 1));
		}
	}
}
