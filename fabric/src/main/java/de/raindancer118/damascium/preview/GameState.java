package de.raindancer118.damascium.preview;

import de.raindancer118.damascium.engine.Engine;
import de.raindancer118.damascium.mixin.preview.CameraAccessor;
import de.raindancer118.damascium.mixin.preview.GameRendererAccessor;
import de.raindancer118.damascium.mixin.preview.MinecraftAccessor;
import de.raindancer118.damascium.mixin.preview.OptionsAccessor;
import de.raindancer118.damascium.mixin.preview.ParticleEngineAccessor;
import java.util.IdentityHashMap;
import java.util.List;
import java.util.Map;
import java.util.Queue;
import net.minecraft.client.CameraType;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.multiplayer.MultiPlayerGameMode;
import net.minecraft.client.particle.Particle;
import net.minecraft.client.particle.ParticleRenderType;
import net.minecraft.client.particle.TrackingEmitter;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.client.renderer.LevelRenderer;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.phys.HitResult;

/** Everything in the game that belongs to one world. The {@link Preview} and the world of the player take turns with it. */
record GameState(ClientLevel level, LocalPlayer player, MultiPlayerGameMode mode, Entity cameraEntity, HitResult hit, Entity picked,
		LevelRenderer renderer, Engine engine, CameraType angle, int serverDistance, Zoom zoom, EyeHeight eyeHeight, boolean hasHand,
		boolean hasOutline, Particles particles) {
	/** How much wider the view is when running, and what it was in the last tick. */
	record Zoom(float now, float before) {
		static final Zoom NONE = new Zoom(1, 1);
	}

	/** How far the camera has got up or down when sneaking. */
	record EyeHeight(float now, float before) {
		static final EyeHeight NONE = new EyeHeight(0, 0);
	}

	record Particles(Map<ParticleRenderType, Queue<Particle>> flying, List<Particle> waiting, List<TrackingEmitter> emitters) {
		static final Particles NONE = new Particles(Map.of(), List.of(), List.of());

		static Particles of(ParticleEngineAccessor engine) {
			return new Particles(new IdentityHashMap<>(engine.damascium$particles()), List.copyOf(engine.damascium$waiting()),
					List.copyOf(engine.damascium$emitters()));
		}

		private void apply(ParticleEngineAccessor engine) {
			engine.damascium$particles().clear();
			engine.damascium$particles().putAll(flying);
			engine.damascium$waiting().clear();
			engine.damascium$waiting().addAll(waiting);
			engine.damascium$emitters().clear();
			engine.damascium$emitters().addAll(emitters);
		}
	}

	static GameState of(Minecraft game) {
		var view = (GameRendererAccessor) game.gameRenderer;
		var camera = (CameraAccessor) game.gameRenderer.getMainCamera();
		return new GameState(game.level, game.player, game.gameMode, game.cameraEntity, game.hitResult, game.crosshairPickEntity,
				game.levelRenderer, Engine.current(), game.options.getCameraType(),
				((OptionsAccessor) game.options).damascium$serverRenderDistance(), new Zoom(view.damascium$fov(), view.damascium$oldFov()),
				new EyeHeight(camera.damascium$eyeHeight(), camera.damascium$eyeHeightOld()), game.gameRenderer.renderHand,
				view.damascium$drawsOutline(), Particles.of((ParticleEngineAccessor) game.particleEngine));
	}

	void apply(Minecraft game) {
		game.level = level;
		game.player = player;
		game.gameMode = mode;
		game.cameraEntity = cameraEntity;
		game.hitResult = hit;
		game.crosshairPickEntity = picked;
		((MinecraftAccessor) game).damascium$levelRenderer(renderer);
		Engine.show(engine);
		game.options.setCameraType(angle);
		game.options.setServerRenderDistance(serverDistance);
		var view = (GameRendererAccessor) game.gameRenderer;
		view.damascium$fov(zoom.now);
		view.damascium$oldFov(zoom.before);
		var camera = (CameraAccessor) game.gameRenderer.getMainCamera();
		camera.damascium$eyeHeight(eyeHeight.now);
		camera.damascium$eyeHeightOld(eyeHeight.before);
		game.gameRenderer.setRenderHand(hasHand);
		game.gameRenderer.setRenderBlockOutline(hasOutline);
		var sparks = (ParticleEngineAccessor) game.particleEngine;
		particles.apply(sparks);
		sparks.damascium$level(level);
	}
}
