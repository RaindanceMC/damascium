package de.raindancer118.damascium.mixin.quality;

import de.raindancer118.damascium.engine.ScaledWorld;
import net.minecraft.client.DeltaTracker;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.GameRenderer;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** Applied before the others, because the last place takes its picture at the same point and wants the finished one. */
@Mixin(value = GameRenderer.class, priority = 900)
abstract class GameRendererMixin {
	@Shadow
	@Final
	Minecraft minecraft;

	@Shadow
	public abstract boolean isPanoramicMode();

	@Inject(
			method = "renderLevel",
			at = @At(
					value = "INVOKE",
					target = "Lnet/minecraft/client/renderer/LevelRenderer;renderLevel(Lnet/minecraft/client/DeltaTracker;Z"
							+ "Lnet/minecraft/client/Camera;Lnet/minecraft/client/renderer/GameRenderer;Lnet/minecraft/client/renderer/LightTexture;Lorg/joml/Matrix4f;Lorg/joml/Matrix4f;)V"))
	private void damascium$shrink(DeltaTracker delta, CallbackInfo ci) {
		ScaledWorld.begin(minecraft.levelRenderer, isPanoramicMode());
	}

	@Inject(
			method = "renderLevel",
			at = @At(
					value = "INVOKE_STRING",
					target = "Lnet/minecraft/util/profiling/ProfilerFiller;popPush(Ljava/lang/String;)V",
					args = "ldc=hand"))
	private void damascium$enlarge(DeltaTracker delta, CallbackInfo ci) {
		ScaledWorld.end();
	}
}
