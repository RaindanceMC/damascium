package de.raindancer118.damascium.preview;

import com.mojang.blaze3d.pipeline.RenderTarget;
import com.mojang.blaze3d.pipeline.TextureTarget;
import com.mojang.blaze3d.systems.RenderSystem;
import de.raindancer118.damascium.mixin.preview.GameRendererAccessor;
import de.raindancer118.damascium.mixin.preview.MinecraftAccessor;
import net.minecraft.client.DeltaTracker;
import net.minecraft.client.Minecraft;
import net.minecraft.client.TextureFilteringMethod;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.renderer.GameRenderer;
import net.minecraft.client.renderer.LevelRenderer;
import net.minecraft.world.entity.Entity;

/**
 * Everything in Minecraft that draws a world. The preview has its own, with its own camera, so that nothing of the world has to be put
 * aside. Only the target is shared: every frame begins with an empty one.
 *
 * @param eyes null as long as nobody looks, the camera finds the player then
 */
record Renderers(GameRenderer view, LevelRenderer sections, Entity eyes) {
	/** After so many ticks a new camera has the height and the field of view of its player. */
	private static final int FOCUSING = 40;

	static Renderers of(Minecraft game) {
		return new Renderers(game.gameRenderer, game.levelRenderer, game.getCameraEntity());
	}

	static Renderers create(Minecraft game) {
		var view = new GameRenderer(game, game.getEntityRenderDispatcher().getItemInHandRenderer(), game.renderBuffers(),
				game.getBlockRenderer());
		var sections = new LevelRenderer(game, game.getEntityRenderDispatcher(), game.getBlockEntityRenderDispatcher(),
				game.renderBuffers(),
				view.getLevelRenderState(), view.getFeatureRenderDispatcher());
		// Makes the sky
		sections.onResourceManagerReload(game.getResourceManager());
		return new Renderers(view, sections, null);
	}

	LevelRenderer extractor() {
		return sections;
	}

	void apply(Minecraft game) {
		var inside = (MinecraftAccessor) game;
		inside.damascium$gameRenderer(view);
		inside.damascium$levelRenderer(sections);
		inside.damascium$cameraEntity(eyes);
	}

	/** Minecraft reads the picture of the clouds only once, and only for the world. */
	void takeClouds(Renderers from) {
		sections.getCloudRenderer().texture = from.sections.getCloudRenderer().texture;
	}

	void look(ClientLevel level, Entity player) {
		view.setLevel(level);
		view.updateCamera(DeltaTracker.ONE);
		for (int i = 0; i < FOCUSING; i++) {
			view.getMainCamera().tick();
			((GameRendererAccessor) view).damascium$focus();
		}
		sections.setLevel(level);
	}

	/** Builds all terrain again. */
	void rebuild() {
		sections.allChanged();
	}

	/** A whole frame without the interface, until the graphics card has it. */
	void draw(Minecraft game) {
		var steps = (GameRendererAccessor) view;
		var delta = DeltaTracker.ONE;
		var target = game.getMainRenderTarget();
		var camera = view.getMainCamera();
		RenderSystem.getDevice().createCommandEncoder().clearColorAndDepthTextures(target.getColorTexture(), 0, target.getDepthTexture(),
				1);
		try (var ignored = sections.collectPerFrameGizmos()) {
			view.updateCamera(delta);
			camera.tick();
			view.updateCamera(delta);
			view.getGlobalSettingsUniform().update(target.width, target.height, game.options.glintStrength().get(),
					game.level.getGameTime(),
					delta, game.options.getMenuBackgroundBlurriness(), camera,
					game.options.textureFiltering().get() == TextureFilteringMethod.RGSS);
			view.lightTexture().tick();
			view.renderLevel(delta);
		}
		steps.damascium$fog().endFrame();
		view.getSubmitNodeStorage().endFrame();
		view.getFeatureRenderDispatcher().endFrame();
		steps.damascium$pictures().endFrame();
	}

	/** After everything that belongs to the picture. */
	void endFrame() {
		RenderSystem.getDynamicUniforms().reset();
		sections.endFrame();
	}

	/** Another mod ended the frame in the middle. */
	static void recover() {
		RenderSystem.getModelViewStack().clear();
	}

	static RenderTarget picture(int width, int height) {
		return new TextureTarget("Preview", width, height, false);
	}

	void copyTo(RenderTarget picture) {
		RenderSystem.getDevice().createCommandEncoder().copyTextureToTexture(
				Minecraft.getInstance().getMainRenderTarget().getColorTexture(),
				picture.getColorTexture(), 0, 0, 0, 0, 0, picture.width, picture.height);
	}

	/** @return how many sections are in the picture if Minecraft draws them itself, 0 as long as some are missing */
	int finished() {
		return sections.hasRenderedAllSections() ? sections.countRenderedSections() : 0;
	}

	void close() {
		sections.setLevel(null);
		sections.close();
		view.close();
	}
}
