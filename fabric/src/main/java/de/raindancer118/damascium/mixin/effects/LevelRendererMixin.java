package de.raindancer118.damascium.mixin.effects;

import com.llamalad7.mixinextras.injector.ModifyExpressionValue;
import com.llamalad7.mixinextras.injector.v2.WrapWithCondition;
import de.raindancer118.damascium.batch.Batching;
import de.raindancer118.damascium.effects.Effects;
import de.raindancer118.damascium.effects.Hinged;
import de.raindancer118.damascium.effects.Movers;
import de.raindancer118.damascium.effects.Splashes;
import net.minecraft.client.Camera;
import net.minecraft.client.DeltaTracker;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.renderer.GameRenderer;
import net.minecraft.client.renderer.LevelRenderer;
import net.minecraft.client.renderer.LightTexture;
import net.minecraft.client.renderer.RenderBuffers;
import net.minecraft.core.BlockPos;
import net.minecraft.core.particles.ParticleOptions;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.biome.Biome;
import net.minecraft.world.level.block.state.BlockState;
import org.joml.Matrix4f;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** Leaves out the rain and the splashes that the living world has its own for, and draws the blocks that move. */
@Mixin(LevelRenderer.class)
abstract class LevelRendererMixin {
	@Shadow
	@Final
	private RenderBuffers renderBuffers;

	@Inject(method = "blockChanged", at = @At("HEAD"))
	private void damascium$turns(BlockGetter level, BlockPos pos, BlockState before, BlockState now, int flags, CallbackInfo ci) {
		Hinged.changed(level, pos, before, now);
	}

	@Inject(
			method = "renderLevel",
			at = @At(
					value = "INVOKE_STRING",
					target = "Lnet/minecraft/util/profiling/ProfilerFiller;popPush(Ljava/lang/String;)V",
					args = "ldc=blockentities"))
	private void damascium$moving(DeltaTracker delta, boolean outline, Camera camera, GameRenderer game, LightTexture light, Matrix4f view,
			Matrix4f projection, CallbackInfo ci) {
		var buffers = renderBuffers.bufferSource();
		Movers.draw(buffers, camera.getPosition(), delta.getGameTimeDeltaPartialTick(false),
				buffers instanceof Batching batching ? batching::damascium$next : () -> {});
	}

	@ModifyExpressionValue(
			method = "renderSnowAndRain",
			at = @At(
					value = "INVOKE",
					target = "Lnet/minecraft/world/level/biome/Biome;getPrecipitationAt(Lnet/minecraft/core/BlockPos;)Lnet/minecraft/world/level/biome/Biome$Precipitation;"))
	private Biome.Precipitation damascium$ownRain(Biome.Precipitation kind) {
		return kind == Biome.Precipitation.RAIN && Effects.replacesRain() ? Biome.Precipitation.NONE : kind;
	}

	@WrapWithCondition(
			method = "tickRain",
			at = @At(
					value = "INVOKE",
					target = "Lnet/minecraft/client/multiplayer/ClientLevel;addParticle(Lnet/minecraft/core/particles/ParticleOptions;DDDDDD)V"))
	private boolean damascium$ownSplash(ClientLevel level, ParticleOptions kind, double x, double y, double z, double speedX, double speedY,
			double speedZ) {
		return !Splashes.rain(kind, x, y, z);
	}
}
