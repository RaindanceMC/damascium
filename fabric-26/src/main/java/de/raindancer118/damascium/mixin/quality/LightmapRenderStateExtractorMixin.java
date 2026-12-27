package de.raindancer118.damascium.mixin.quality;

import com.llamalad7.mixinextras.sugar.Local;
import de.raindancer118.damascium.helpers.NightEyes;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.LightmapRenderStateExtractor;
import net.minecraft.world.effect.MobEffects;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** Minecraft makes the light map anew once in each tick. In between it only has to if the eyes have changed, see {@link NightEyes}. */
@Mixin(LightmapRenderStateExtractor.class)
abstract class LightmapRenderStateExtractorMixin {
	@Shadow
	private boolean needsUpdate;
	@Shadow
	@Final
	private Minecraft minecraft;

	@Inject(method = "extract", at = @At("HEAD"))
	private void damascium$getUsedToIt(CallbackInfo ci, @Local(argsOnly = true) float partialTick) {
		needsUpdate |= NightEyes.next();
		if (needsUpdate) {
			NightEyes.prepare(minecraft.player == null ? 0
					: minecraft.player.getEffectBlendFactor(MobEffects.DARKNESS, partialTick)
							* minecraft.options.darknessEffectScale().get().floatValue());
		}
	}
}
