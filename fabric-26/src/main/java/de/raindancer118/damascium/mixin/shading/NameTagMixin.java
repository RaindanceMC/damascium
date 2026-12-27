package de.raindancer118.damascium.mixin.shading;

import de.raindancer118.damascium.shading.Frame;
import net.minecraft.client.renderer.SubmitNodeCollection;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/**
 * Tells the shader pack which letters are a name, many packs draw those brighter. What is noted down remembers it, see
 * {@link SubmitsMixin}.
 */
@Mixin(SubmitNodeCollection.class)
abstract class NameTagMixin {
	@Unique
	private int damascium$owner;

	@Inject(method = "submitNameTag", at = @At("HEAD"))
	private void damascium$name(CallbackInfo ci) {
		damascium$owner = Frame.nameTag();
	}

	@Inject(method = "submitNameTag", at = @At("RETURN"))
	private void damascium$done(CallbackInfo ci) {
		Frame.restore(damascium$owner);
	}
}
