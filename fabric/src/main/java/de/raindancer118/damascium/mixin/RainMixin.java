package de.raindancer118.damascium.mixin;

import com.llamalad7.mixinextras.injector.ModifyExpressionValue;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import com.llamalad7.mixinextras.sugar.Local;
import com.mojang.blaze3d.vertex.MeshData;
import de.raindancer118.damascium.engine.Rain;
import net.minecraft.client.renderer.LevelRenderer;
import net.minecraft.core.BlockPos;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/**
 * Leaves out the columns of rain and snow that are outside of the view, and draws the others without the empty parts of their texture
 * (lemma 35 of docs/PROOF.md). Other mods that change the weather come first.
 */
@Mixin(value = LevelRenderer.class, priority = 1100)
abstract class RainMixin {
	/** Whether columns nobody can see may be left out. */
	@Unique
	private boolean damascium$knowsView;

	@Inject(
			method = "renderSnowAndRain",
			at = @At(
					value = "INVOKE",
					target = "Lcom/mojang/blaze3d/systems/RenderSystem;setShader(Ljava/util/function/Supplier;)V",
					shift = At.Shift.AFTER,
					remap = false))
	private void damascium$beginRain(CallbackInfo info) {
		damascium$knowsView = Rain.begin();
	}

	/** The place is the column, and Minecraft goes on with the next one if it never rains there. */
	@ModifyExpressionValue(
			method = "renderSnowAndRain",
			at = @At(value = "INVOKE", target = "Lnet/minecraft/world/level/biome/Biome;hasPrecipitation()Z"))
	private boolean damascium$rainInView(boolean rains, @Local(argsOnly = true, ordinal = 0) double x,
			@Local(argsOnly = true, ordinal = 1) double y, @Local(argsOnly = true, ordinal = 2) double z,
			@Local(ordinal = 3) int reach, @Local BlockPos.MutableBlockPos column) {
		return rains && (!damascium$knowsView || Rain.isInView(column.getX(), column.getZ(), x, y, z, reach));
	}

	@WrapOperation(
			method = "renderSnowAndRain",
			at = @At(
					value = "INVOKE",
					target = "Lcom/mojang/blaze3d/vertex/BufferUploader;drawWithShader(Lcom/mojang/blaze3d/vertex/MeshData;)V"))
	private void damascium$rain(MeshData mesh, Operation<Void> draw) {
		if (Rain.draw(mesh)) {
			mesh.close();
		} else {
			draw.call(mesh);
		}
	}
}
