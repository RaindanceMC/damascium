package de.raindancer118.damascium.mixin.quality;

import com.llamalad7.mixinextras.injector.ModifyExpressionValue;
import de.raindancer118.damascium.Settings;
import de.raindancer118.damascium.helpers.Lids;
import net.minecraft.client.renderer.blockentity.ChestRenderer;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

/** Chests can look like presents all year or never. Minecraft wraps them only around Christmas. Their lids can move softly. */
@Mixin(ChestRenderer.class)
abstract class ChestRendererMixin {
	/** @param isChristmas as of the last time resources were loaded */
	@ModifyExpressionValue(
			method = "extractRenderState(Lnet/minecraft/world/level/block/entity/BlockEntity;Lnet/minecraft/client/renderer/blockentity/state/ChestRenderState;FLnet/minecraft/world/phys/Vec3;Lnet/minecraft/client/renderer/feature/ModelFeatureRenderer$CrumblingOverlay;)V",
			at = @At(value = "FIELD", target = "Lnet/minecraft/client/renderer/blockentity/ChestRenderer;xmasTextures:Z"))
	private boolean damascium$presents(boolean isChristmas) {
		int wish = Settings.get().christmasChests;
		return wish == 0 ? isChristmas : wish == 1;
	}

	@ModifyExpressionValue(
			method = "extractRenderState(Lnet/minecraft/world/level/block/entity/BlockEntity;Lnet/minecraft/client/renderer/blockentity/state/ChestRenderState;FLnet/minecraft/world/phys/Vec3;Lnet/minecraft/client/renderer/feature/ModelFeatureRenderer$CrumblingOverlay;)V",
			at = @At(value = "INVOKE", target = "Lit/unimi/dsi/fastutil/floats/Float2FloatFunction;get(F)F", remap = false))
	private float damascium$lid(float open) {
		return Lids.ofChest(open);
	}
}
