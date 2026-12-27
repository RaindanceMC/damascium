package de.raindancer118.damascium.preview;

import com.mojang.blaze3d.pipeline.RenderTarget;
import com.mojang.blaze3d.pipeline.TextureTarget;
import com.mojang.blaze3d.systems.RenderSystem;
import de.raindancer118.damascium.mixin.preview.GameRendererAccessor;
import de.raindancer118.damascium.mixin.preview.MinecraftAccessor;
import net.minecraft.client.DeltaTracker;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.renderer.GameRenderer;
import net.minecraft.client.renderer.LevelRenderer;
import net.minecraft.world.entity.Entity;

/**
 * Everything in Minecraft that draws a world. The preview has its own, with its own camera, so that nothing of the world has to be put
 * aside. Only the target is shared: every frame begins with an empty one.
 */
record Renderers(GameRenderer view, LevelRenderer sections) {
	/** After so many ticks a new camera has the height and the field of view of its player. */
	private static final int FOCUSING = 40;

	static Renderers of(Minecraft game) {
		return new Renderers(game.gameRenderer, game.levelRenderer);
	}

	static Renderers create(Minecraft game) {
		var view = new GameRenderer(game, game.getEntityRenderDispatcher().getItemInHandRenderer(), game.renderBuffers(),
				game.getModelManager());
		var sections = new LevelRenderer(game, game.getEntityRenderDispatcher(), game.getBlockEntityRenderDispatcher(),
				game.renderBuffers(),
				view.getGameRenderState(), view.getFeatureRenderDispatcher());
		// Makes the sky
		sections.onResourceManagerReload(game.getResourceManager());
		return new Renderers(view, sections);
	}

	LevelRenderer extractor() {
		return sections;
	}

	void apply(Minecraft game) {
		var inside = (MinecraftAccessor) game;
		inside.damascium$gameRenderer(view);
		inside.damascium$levelRenderer(sections);
	}

	/** Minecraft reads the picture of the clouds only once, and only for the world. */
	void takeClouds(Renderers from) {
		sections.getCloudRenderer().texture = from.sections.getCloudRenderer().texture;
	}

	void look(ClientLevel level, Entity player) {
		view.setLevel(level);
		view.getMainCamera().setEntity(player);
		for (int i = 0; i < FOCUSING; i++) {
			view.getMainCamera().tick();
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
		var light = view.lightmapRenderStateExtractor;
		var delta = DeltaTracker.ONE;
		try (var ignored = sections.collectPerFrameGizmos()) {
			var camera = view.getMainCamera();
			camera.tick();
			view.update(delta, true);
			light.tick();
			steps.damascium$extractWindow();
			steps.damascium$extractOptions();
			light.extract(view.getGameRenderState().lightmapRenderState, 1);
			steps.damascium$extractCamera(delta, 1, 1);
			sections.extractLevel(delta, camera, 1);
			view.render(delta, true);
		}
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
