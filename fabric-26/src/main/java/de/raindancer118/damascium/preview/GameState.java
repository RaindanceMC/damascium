package de.raindancer118.damascium.preview;

import com.mojang.renderpearl.api.buffers.GpuBufferSlice;
import com.mojang.blaze3d.systems.RenderSystem;
import de.raindancer118.damascium.engine.Engine;
import de.raindancer118.damascium.mixin.preview.MinecraftAccessor;
import de.raindancer118.damascium.mixin.preview.OptionsAccessor;
import net.minecraft.client.CameraType;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.multiplayer.MultiPlayerGameMode;
import net.minecraft.client.particle.ParticleEngine;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.phys.HitResult;

/** Everything in the game that belongs to one world. The {@link Preview} and the world of the player take turns with it. */
record GameState(ClientLevel level, LocalPlayer player, MultiPlayerGameMode mode, HitResult hit, Entity picked, Renderers renderers,
		ParticleEngine particles, Engine engine, CameraType angle, int serverDistance, GpuBufferSlice fog) {
	static GameState of(Minecraft game) {
		return new GameState(game.level, game.player, game.gameMode, game.hitResult, game.crosshairPickEntity, Renderers.of(game),
				game.particleEngine, Engine.current(), game.options.getCameraType(),
				((OptionsAccessor) game.options).damascium$serverRenderDistance(), RenderSystem.getShaderFog());
	}

	void apply(Minecraft game) {
		game.level = level;
		game.player = player;
		game.gameMode = mode;
		game.hitResult = hit;
		game.crosshairPickEntity = picked;
		renderers.apply(game);
		((MinecraftAccessor) game).damascium$particleEngine(particles);
		Engine.show(engine);
		game.options.setCameraType(angle);
		game.options.setServerRenderDistance(serverDistance);
		RenderSystem.setShaderFog(fog);
	}
}
