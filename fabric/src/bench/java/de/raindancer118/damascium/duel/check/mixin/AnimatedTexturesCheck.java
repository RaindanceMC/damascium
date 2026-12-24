package de.raindancer118.damascium.duel.check.mixin;

import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import de.raindancer118.damascium.duel.check.Atlas;
import net.minecraft.client.renderer.texture.TextureAtlas;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

/** Moving textures end up with the same pixels as with Minecraft's own way. */
@Mixin(TextureAtlas.class)
abstract class AnimatedTexturesCheck {
	@WrapOperation(
			method = "tick",
			at = @At(value = "INVOKE", target = "Lnet/minecraft/client/renderer/texture/TextureAtlas;cycleAnimationFrames()V"))
	private void duel$twice(TextureAtlas atlas, Operation<Void> original) {
		Atlas.tick(atlas, () -> original.call(atlas));
	}
}
