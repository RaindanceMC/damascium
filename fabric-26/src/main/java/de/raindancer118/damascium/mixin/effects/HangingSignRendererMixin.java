package de.raindancer118.damascium.mixin.effects;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.math.Transformation;
import de.raindancer118.damascium.effects.Board;
import net.minecraft.client.renderer.blockentity.HangingSignRenderer;
import net.minecraft.client.renderer.blockentity.state.HangingSignRenderState;
import net.minecraft.client.renderer.blockentity.state.SignRenderState;
import net.minecraft.client.renderer.feature.ModelFeatureRenderer;
import net.minecraft.world.level.block.entity.SignBlockEntity;
import net.minecraft.world.phys.Vec3;
import org.joml.Matrix4f;
import org.joml.Matrix4fc;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** Lets signs swing around the points they hang on. The game only draws their text here. */
@Mixin(HangingSignRenderer.class)
abstract class HangingSignRendererMixin {
	@Inject(
			method = "extractRenderState(Lnet/minecraft/world/level/block/entity/SignBlockEntity;Lnet/minecraft/client/renderer/blockentity/state/HangingSignRenderState;FLnet/minecraft/world/phys/Vec3;Lnet/minecraft/client/renderer/feature/ModelFeatureRenderer$CrumblingOverlay;)V",
			at = @At("TAIL"))
	private void damascium$swing(SignBlockEntity sign, HangingSignRenderState state, float partialTick, Vec3 camera,
			ModelFeatureRenderer.CrumblingOverlay breaking, CallbackInfo ci) {
		var board = Board.of(sign);
		if (board != null) {
			var pose = new PoseStack();
			board.swing(pose, partialTick);
			var swung = pose.last().pose();
			state.transformations = new SignRenderState.SignTransformations(damascium$with(swung, state.transformations.frontText()),
					damascium$with(swung, state.transformations.backText()));
		}
	}

	@Unique
	private static Transformation damascium$with(Matrix4fc swung, Transformation text) {
		return new Transformation(new Matrix4f(swung).mul(text.getMatrix()));
	}
}
