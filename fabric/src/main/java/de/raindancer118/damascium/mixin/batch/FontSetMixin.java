package de.raindancer118.damascium.mixin.batch;

import de.raindancer118.damascium.batch.StaticBlockEntities;
import net.minecraft.client.gui.font.FontSet;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** Letters move to other textures, for example when somebody turns Unicode letters on. */
@Mixin(FontSet.class)
abstract class FontSetMixin {
	@Inject(method = "resetTextures", at = @At("HEAD"))
	private void damascium$forget(CallbackInfo ci) {
		StaticBlockEntities.forget();
	}
}
