package de.raindancer118.damascium.mixin.quality;

import com.llamalad7.mixinextras.sugar.Local;
import com.mojang.renderpearl.api.commands.RenderPass;
import de.raindancer118.damascium.engine.Mood;
import de.raindancer118.damascium.helpers.NightEyes;
import net.minecraft.client.renderer.Lightmap;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** Gives the light map the color of the day and brightens it for {@link NightEyes}, as soon as it is drawn. */
@Mixin(Lightmap.class)
abstract class LightmapMixin {
	@Inject(
			method = "render",
			at = @At(value = "INVOKE", target = "Lcom/mojang/renderpearl/api/commands/RenderPass;draw(IIII)V", shift = At.Shift.AFTER))
	private void damascium$brighten(CallbackInfo ci, @Local RenderPass pass) {
		Mood.tint(pass);
		NightEyes.brighten(pass);
	}
}
