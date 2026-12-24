package de.raindancer118.damascium.duel.mixin;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.math.Axis;
import de.raindancer118.damascium.duel.GpuTimer;
import net.minecraft.client.DeltaTracker;
import net.minecraft.client.renderer.GameRenderer;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** Marks where a frame begins and ends for the clock of the graphics card. */
@Mixin(GameRenderer.class)
abstract class GameRendererMixin {
	@Unique
	private static final boolean duel$WALKING = Boolean.getBoolean("duel.walk");

	/** Moves the picture as if the camera walked: -Dduel.walk=true. */
	@Inject(method = "bobHurt", at = @At("RETURN"))
	private void duel$walk(PoseStack pose, float partial, CallbackInfo ci) {
		if (duel$WALKING) {
			double step = System.nanoTime() / 2e8;
			float side = (float) Math.sin(step);
			float up = (float) Math.abs(Math.cos(step));
			pose.translate(side * 0.05F, -up * 0.1F, 0);
			pose.mulPose(Axis.ZP.rotationDegrees(side * 0.3F));
			pose.mulPose(Axis.XP.rotationDegrees(up * 0.5F));
		}
	}

	@Inject(method = "render", at = @At("HEAD"))
	private void duel$begin(DeltaTracker delta, boolean level, CallbackInfo ci) {
		GpuTimer.beginFrame();
	}

	@Inject(method = "render", at = @At("RETURN"))
	private void duel$end(DeltaTracker delta, boolean level, CallbackInfo ci) {
		GpuTimer.endFrame();
	}
}
