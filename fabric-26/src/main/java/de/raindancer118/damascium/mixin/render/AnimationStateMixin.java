package de.raindancer118.damascium.mixin.render;

import de.raindancer118.damascium.engine.Engine;
import de.raindancer118.damascium.engine.TextureHoles;
import net.minecraft.client.renderer.texture.SpriteContents;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** Every new picture of an animated texture comes through here. */
@Mixin(SpriteContents.AnimationState.class)
abstract class AnimationStateMixin implements TextureHoles {
	@Unique
	private boolean damascium$holes = true;

	@Override
	public void damascium$setHoles(boolean holes) {
		damascium$holes = holes;
	}

	@Inject(method = "drawToAtlas", at = @At("HEAD"))
	private void damascium$moveHoles(CallbackInfo ci) {
		if (damascium$holes) {
			Engine.texturesChanged();
		}
	}
}
