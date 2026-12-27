package de.raindancer118.damascium.card;

import com.mojang.blaze3d.GpuFormat;
import com.mojang.blaze3d.pipeline.TextureTarget;
import com.mojang.blaze3d.textures.GpuTexture;
import com.mojang.blaze3d.textures.GpuTextureView;

/**
 * A picture as large as the window, which only takes its place on the graphics card once somebody asks for it. Minecraft keeps one of them
 * ready for glowing mobs. It clears it before it draws, so nobody can tell. See docs/PROOF.md, lemma 47.
 */
public final class LateTarget extends TextureTarget {
	/** The constructor of Minecraft's class sets this already, so there must not be a value here. */
	private boolean isWaiting;

	public LateTarget(String label, int width, int height, boolean useDepth, GpuFormat color) {
		super(label, width, height, useDepth, color);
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
	public void blitAndBlendToTexture(GpuTextureView output, GpuTextureView outputDepth) {
		if (!isWaiting) {
			super.blitAndBlendToTexture(output, outputDepth);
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
