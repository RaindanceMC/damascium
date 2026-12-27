package de.raindancer118.damascium.card;

import com.mojang.blaze3d.pipeline.TextureTarget;
import com.mojang.renderpearl.api.GpuFormat;
import com.mojang.renderpearl.api.textures.GpuTexture;
import com.mojang.renderpearl.api.textures.GpuTextureView;

/**
 * A picture as large as the window, which only takes its place on the graphics card once somebody asks for it. Minecraft keeps two of them
 * ready for glowing mobs and for effects over the whole picture. It clears both before it draws, so nobody can tell. See docs/PROOF.md,
 * lemma 47.
 */
public final class LateTarget extends TextureTarget {
	/** The constructor of Minecraft's class sets this already, so there must not be a value here. */
	private boolean isWaiting;

	public LateTarget(String label, int width, int height, GpuFormat color, GpuFormat depth) {
		super(label, width, height, color, depth);
	}

	@Override
	public void createBuffers(int newWidth, int newHeight) {
		width = newWidth;
		height = newHeight;
		isWaiting = true;
	}

	@Override
	public void destroyBuffers() {
		isWaiting = false;
		super.destroyBuffers();
	}

	private void arrive() {
		if (isWaiting) {
			isWaiting = false;
			super.createBuffers(width, height);
		}
	}

	/** Minecraft reads its own field here, and as long as nobody has asked there is nothing in the picture. */
	@Override
	public void blitAndBlendToTexture(GpuTextureView output) {
		if (!isWaiting) {
			super.blitAndBlendToTexture(output);
		}
	}

	@Override
	public GpuTexture getColorTexture() {
		arrive();
		return super.getColorTexture();
	}

	@Override
	public GpuTextureView getColorTextureView() {
		arrive();
		return super.getColorTextureView();
	}

	@Override
	public GpuTexture getDepthTexture() {
		arrive();
		return super.getDepthTexture();
	}

	@Override
	public GpuTextureView getDepthTextureView() {
		arrive();
		return super.getDepthTextureView();
	}
}
