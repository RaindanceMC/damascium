package de.raindancer118.damascium.mixin.card;

import com.llamalad7.mixinextras.injector.ModifyExpressionValue;
import de.raindancer118.damascium.card.TitlePicture;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.CubeMap;
import net.minecraft.client.renderer.texture.CubeMapTexture;
import net.minecraft.resources.Identifier;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** See {@link TitlePicture}. */
@Mixin(CubeMap.class)
abstract class CubeMapMixin {
	@Shadow
	@Final
	private Identifier location;

	@ModifyExpressionValue(
			method = "registerTextures",
			at = @At(
					value = "NEW",
					target = "(Lnet/minecraft/resources/Identifier;)Lnet/minecraft/client/renderer/texture/CubeMapTexture;"))
	private CubeMapTexture damascium$readAhead(CubeMapTexture texture) {
		return new TitlePicture(location);
	}

	/** Minecraft first asks for the picture in the middle of its render pass, where nothing can be sent to the graphics card any more. */
	@Inject(method = "render", at = @At("HEAD"))
	private void damascium$arrive(CallbackInfo ci) {
		var textures = Minecraft.getInstance().getTextureManager();
		if (textures.getTexture(location) instanceof TitlePicture picture) {
			picture.arrive(textures);
		}
	}
}
