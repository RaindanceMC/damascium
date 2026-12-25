package de.raindancer118.damascium.mixin.quality;

import de.raindancer118.damascium.engine.Mood;
import de.raindancer118.damascium.helpers.NightEyes;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.LightTexture;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.ModifyArg;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** Gives the colors of the light map the time of day and brightens them for {@link NightEyes}, right before they are stored. */
@Mixin(LightTexture.class)
abstract class LightTextureMixin {
	@Shadow
	@Final
	private Minecraft minecraft;
	@Shadow
	private boolean updateLightTexture;
	@Unique
	private float damascium$share;

	@Shadow
	protected abstract float getDarknessGamma(float partialTick);

	/** Minecraft makes the map anew once in each tick. In between it only has to if the eyes have changed. */
	@Inject(method = "updateLightTexture", at = @At("HEAD"))
	private void damascium$getUsedToIt(float partialTick, CallbackInfo ci) {
		updateLightTexture |= NightEyes.next();
		if (updateLightTexture) {
			boolean isNeeded = NightEyes.share(0) > 0;
			damascium$share = isNeeded
					? NightEyes.share(getDarknessGamma(partialTick) * minecraft.options.darknessEffectScale().get().floatValue())
					: 0;
		}
	}

	@ModifyArg(
			method = "updateLightTexture",
			at = @At(value = "INVOKE", target = "Lcom/mojang/blaze3d/platform/NativeImage;setPixelRGBA(III)V"),
			index = 2)
	private int damascium$brighten(int block, int sky, int color) {
		int tinted = Mood.isTinting() ? Mood.tinted(color, block, sky) : color;
		return damascium$share == 0 ? tinted : NightEyes.brighter(tinted, damascium$share);
	}
}
