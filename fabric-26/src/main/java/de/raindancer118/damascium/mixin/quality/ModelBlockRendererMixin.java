package de.raindancer118.damascium.mixin.quality;

import de.raindancer118.damascium.Settings;
import de.raindancer118.damascium.looks.BlockLooks;
import net.minecraft.client.renderer.block.ModelBlockRenderer;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.ModifyVariable;

/** Twigs are nothing without holes, so leaves that have some are never solid. */
@Mixin(ModelBlockRenderer.class)
abstract class ModelBlockRendererMixin {
	@ModifyVariable(method = "forceOpaque", at = @At("HEAD"), argsOnly = true)
	private static boolean damascium$holes(boolean haveHoles) {
		return haveHoles || BlockLooks.needsHoles(Settings.get());
	}
}
