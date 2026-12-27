package de.raindancer118.damascium.mixin.effects;

import com.mojang.blaze3d.pipeline.RenderTarget;
import com.mojang.blaze3d.systems.RenderPass;
import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.blaze3d.vertex.PoseStack;
import de.raindancer118.damascium.effects.Effects;
import de.raindancer118.damascium.effects.Movers;
import java.util.Optional;
import java.util.OptionalDouble;
import java.util.function.Consumer;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.LevelRenderer;
import net.minecraft.client.renderer.SubmitNodeCollector;
import net.minecraft.client.renderer.state.level.LevelRenderState;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** Draws the living world with the particles of the game, and the blocks that move with its block entities. */
@Mixin(LevelRenderer.class)
abstract class LevelRendererMixin {
	@Inject(method = "submitBlockEntities", at = @At("TAIL"))
	private void damascium$moving(PoseStack pose, LevelRenderState state, SubmitNodeCollector collector, CallbackInfo ci) {
		float partialTick = Minecraft.getInstance().getDeltaTracker().getGameTimeDeltaPartialTick(false);
		Movers.submit(collector, state.cameraRenderState.pos, partialTick);
		Effects.prepare(state.cameraRenderState.pos, partialTick);
	}

	@Inject(
			method = "lambda$addMainPass$0",
			at = @At(
					value = "INVOKE",
					target = "Lnet/minecraft/client/renderer/feature/FeatureRenderDispatcher$PreparedFrame;executeSolid()V",
					shift = At.Shift.AFTER))
	private void damascium$solid(CallbackInfo ci) {
		damascium$draw(Minecraft.getInstance().gameRenderer.mainRenderTarget(), Effects::drawSolid);
	}

	@Inject(
			method = "lambda$addMainPass$0",
			at = @At(
					value = "INVOKE",
					target = "Lnet/minecraft/client/renderer/feature/FeatureRenderDispatcher$PreparedFrame;executeTranslucentAfterTerrain()V",
					shift = At.Shift.AFTER))
	private void damascium$soft(CallbackInfo ci) {
		var particles = ((LevelRenderer) (Object) this).particlesTarget();
		damascium$draw(particles == null ? Minecraft.getInstance().gameRenderer.mainRenderTarget() : particles,
				pass -> Effects.drawSoft(pass, null));
	}

	/** Each kind of thing has a pass of its own here. */
	@Unique
	private static void damascium$draw(RenderTarget target, Consumer<RenderPass> swarms) {
		if (Effects.isShown()) {
			try (var pass = RenderSystem.getDevice().createCommandEncoder().createRenderPass(() -> "Damascium living world",
					target.getColorTextureView(), Optional.empty(), target.getDepthTextureView(), OptionalDouble.empty())) {
				swarms.accept(pass);
			}
		}
	}
}
