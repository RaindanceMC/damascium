package de.raindancer118.damascium.mixin.quality;

import com.llamalad7.mixinextras.injector.ModifyReturnValue;
import com.llamalad7.mixinextras.sugar.Local;
import de.raindancer118.damascium.Details;
import de.raindancer118.damascium.Settings;
import net.minecraft.client.renderer.texture.SpriteContents;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** Moving textures can stand still, all of them or by kind. */
@Mixin(SpriteContents.AnimationState.class)
abstract class AnimationStateMixin {
	@Shadow
	private boolean isDirty;
	@Unique
	private Details.Motion damascium$motion;
	/** Not before the first tick: Minecraft puts the first picture into the atlas with the same calls. */
	@Unique
	private boolean damascium$rests;

	@Inject(method = "<init>", at = @At("RETURN"))
	private void damascium$find(CallbackInfo ci, @Local(argsOnly = true) SpriteContents sprite) {
		damascium$motion = Details.Motion.of(sprite.name().getPath());
	}

	@Inject(method = "tick", at = @At("HEAD"), cancellable = true)
	private void damascium$rest(CallbackInfo ci) {
		damascium$rests = !damascium$motion.isOn(Settings.get());
		if (damascium$rests) {
			isDirty = false;
			ci.cancel();
		}
	}

	/** Textures that fade from one picture to the next are drawn in every tick otherwise. */
	@ModifyReturnValue(method = "needsToDraw", at = @At("RETURN"))
	private boolean damascium$drawsNothing(boolean needsToDraw) {
		return needsToDraw && !damascium$rests;
	}
}
