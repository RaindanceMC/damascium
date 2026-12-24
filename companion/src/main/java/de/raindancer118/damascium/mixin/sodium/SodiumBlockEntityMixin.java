package de.raindancer118.damascium.mixin.sodium;

import com.llamalad7.mixinextras.sugar.Local;
import de.raindancer118.damascium.create.BlockEntityVisibility;
import net.minecraft.world.level.block.entity.BlockEntity;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** Leaves out block entities that are not in the picture. */
@Mixin(targets = "net.caffeinemc.mods.sodium.client.render.SodiumWorldRenderer", remap = false)
abstract class SodiumBlockEntityMixin {
	/** NeoForge tests every block entity against the view, Sodium's replacement loop does not. */
	@Inject(method = "renderBlockEntity", at = @At("HEAD"), cancellable = true)
	private static void damascium$cull(CallbackInfo ci, @Local(argsOnly = true) BlockEntity blockEntity) {
		if (!BlockEntityVisibility.visible(blockEntity)) {
			ci.cancel();
		}
	}
}
