package de.raindancer118.damascium.duel.mixin;

import com.llamalad7.mixinextras.injector.v2.WrapWithCondition;
import de.raindancer118.damascium.duel.Duel;
import net.minecraft.client.renderer.texture.SpriteContents;
import net.minecraft.client.renderer.texture.TextureAtlas;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

/** With -Dduel.still=true water and fire keep their first picture, so that two games can be compared. */
@Mixin(TextureAtlas.class)
abstract class TextureAtlasMixin {
	@WrapWithCondition(
			method = "cycleAnimationFrames",
			at = @At(value = "INVOKE", target = "Lnet/minecraft/client/renderer/texture/SpriteContents$AnimationState;tick()V"))
	private boolean duel$goesOn(SpriteContents.AnimationState state) {
		return !Duel.STILL;
	}
}
