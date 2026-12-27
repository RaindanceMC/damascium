package de.raindancer118.damascium.mixin.effects;

import com.mojang.blaze3d.platform.NativeImage;
import de.raindancer118.damascium.effects.MobColors;
import java.util.concurrent.CompletableFuture;
import net.minecraft.client.renderer.texture.SkinTextureDownloader;
import net.minecraft.core.ClientAsset;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/** Looks at skins on their way to the graphics card, because they are nowhere else afterwards. */
@Mixin(SkinTextureDownloader.class)
abstract class SkinTextureDownloaderMixin {
	@Inject(method = "registerTextureInManager", at = @At("HEAD"))
	private void damascium$colors(ClientAsset.Texture texture, NativeImage image, CallbackInfoReturnable<CompletableFuture<?>> cir) {
		MobColors.learn(texture.texturePath(), image);
	}
}
