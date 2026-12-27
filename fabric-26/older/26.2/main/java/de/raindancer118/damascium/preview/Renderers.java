package de.raindancer118.damascium.preview;

import com.mojang.blaze3d.pipeline.RenderTarget;
import com.mojang.blaze3d.pipeline.TextureTarget;
import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.renderpearl.api.GpuFormat;
import de.raindancer118.damascium.mixin.preview.GameRendererAccessor;
import de.raindancer118.damascium.mixin.preview.MinecraftAccessor;
import net.minecraft.client.DeltaTracker;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.renderer.GameRenderer;
import net.minecraft.client.renderer.LevelRenderer;
import net.minecraft.client.renderer.extract.LevelExtractor;
import net.minecraft.world.entity.Entity;

/**
 * Everything in Minecraft that draws a world. The preview has its own, with its own camera and its own pictures, so that nothing of the
 * world has to be put aside.
 */
record Renderers(GameRenderer view, LevelRenderer sections, LevelExtractor extractor) {
	/** After so many ticks a new camera has the height and the field of view of its player. */
	private static final int FOCUSING = 40;

	static Renderers of(Minecraft game) {
		return new Renderers(game.gameRenderer, game.levelRenderer, game.levelExtractor);
	}

	static Renderers create(Minecraft game) {
		var view = new GameRenderer(game, game.getEntityRenderDispatcher().getItemInHandRenderer(), game.getModelManager());
		var sections = new LevelRenderer(game.getEntityRenderDispatcher(), game.getBlockEntityRenderDispatcher(), game.getModelManager(),
				game.getTextureManager(), game.getAtlasManager(), game.getShaderManager(), view, game.getWindow().getWidth(),
				game.getWindow().getHeight());
		return new Renderers(view, sections, new LevelExtractor(game, view.gameRenderState().levelRenderState, sections));
	}

	void apply(Minecraft game) {
		var inside = (MinecraftAccessor) game;
		inside.damascium$gameRenderer(view);
		inside.damascium$levelRenderer(sections);
		inside.damascium$levelExtractor(extractor);
	}

	/** Minecraft reads the picture of the clouds only once, and only for the world. */
	void takeClouds(Renderers from) {
		sections.cloudRenderer().texture = from.sections.cloudRenderer().texture;
	}

	void look(ClientLevel level, Entity player) {
		view.setLevel(level);
		view.mainCamera().setEntity(player);
		for (int i = 0; i < FOCUSING; i++) {
			view.mainCamera().tick();
		}
		extractor.setLevel(level);
	}

	/** Builds all terrain again. */
	void rebuild() {
		extractor.allChanged();
	}

	/** A whole frame without the interface, until the graphics card has it. */
	void draw(Minecraft game) {
		var steps = (GameRendererAccessor) view;
		var light = view.lightmapRenderStateExtractor;
		var state = view.gameRenderState();
		var delta = DeltaTracker.ONE;
		try (var ignored = extractor.collectPerFrameMainThreadGizmos()) {
			var camera = view.mainCamera();
			camera.tick();
			view.update(delta);
			light.tick();
			steps.damascium$extractWindow();
			steps.damascium$extractOptions();
			state.optionsRenderState.chunkSectionFadeInTime = 0;
			light.extract(state.lightmapRenderState, 1);
			steps.damascium$extractCamera(delta, 1, 1);
			extractor.extract(delta, camera, 1);
		}
		try (var ignored = sections.collectPerFrameRenderThreadGizmos()) {
			view.render(delta, true);
		}
	}

	/** After everything that belongs to the picture. */
	void endFrame() {
		RenderSystem.getDevice().createCommandEncoder().submit();
		RenderSystem.getDynamicUniforms().reset();
		sections.endFrame();
	}

	/** Another mod ended the frame in the middle. */
	static void recover() {
		RenderSystem.getModelViewStack().clear();
	}

	static RenderTarget picture(int width, int height) {
		return new TextureTarget("Preview", width, height, false, GpuFormat.RGBA8_UNORM);
	}

	void copyTo(RenderTarget picture) {
		RenderSystem.getDevice().createCommandEncoder().copyTextureToTexture(view.mainRenderTarget().getColorTexture(),
				picture.getColorTexture(), 0, 0, 0, 0, 0, picture.width, picture.height);
	}

	/** @return how many sections are in the picture if Minecraft draws them itself, 0 as long as some are missing */
	int finished() {
		return sections.hasRenderedAllSections() ? extractor.countRenderedSections() : 0;
	}

	void close() {
		extractor.setLevel(null);
		sections.close();
		view.close();
	}
}
