package de.raindancer118.damascium.mixin.quality;

import com.llamalad7.mixinextras.injector.v2.WrapWithCondition;
import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.blaze3d.vertex.PoseStack;
import de.raindancer118.damascium.Settings;
import de.raindancer118.damascium.engine.Mood;
import java.util.Optional;
import java.util.OptionalDouble;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.SkyRenderer;
import net.minecraft.world.level.MoonPhase;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** Sun, moon and stars can be switched off, each by itself. The {@link Mood} adds something behind them. */
@Mixin(SkyRenderer.class)
abstract class SkyRendererMixin {
	@WrapWithCondition(
			method = "renderSunMoonAndStars",
			at = @At(
					value = "INVOKE",
					target = "Lnet/minecraft/client/renderer/SkyRenderer;renderSun(FLcom/mojang/blaze3d/vertex/PoseStack;)V"))
	private boolean damascium$sun(SkyRenderer sky, float brightness, PoseStack pose) {
		return Settings.get().sun;
	}

	@WrapWithCondition(
			method = "renderSunMoonAndStars",
			at = @At(
					value = "INVOKE",
					target = "Lnet/minecraft/client/renderer/SkyRenderer;renderMoon(Lnet/minecraft/world/level/MoonPhase;FLcom/mojang/blaze3d/vertex/PoseStack;)V"))
	private boolean damascium$moon(SkyRenderer sky, MoonPhase phase, float brightness, PoseStack pose) {
		return Settings.get().moon;
	}

	@WrapWithCondition(
			method = "renderSunMoonAndStars",
			at = @At(
					value = "INVOKE",
					target = "Lnet/minecraft/client/renderer/SkyRenderer;renderStars(FLcom/mojang/blaze3d/vertex/PoseStack;)V"))
	private boolean damascium$stars(SkyRenderer sky, float brightness, PoseStack pose) {
		return Settings.get().stars;
	}

	@Inject(method = "renderSunMoonAndStars", at = @At("TAIL"))
	private void damascium$add(CallbackInfo ci) {
		if (!Mood.addsToSky()) {
			return;
		}
		var target = Minecraft.getInstance().gameRenderer.mainRenderTarget();
		try (var pass = RenderSystem.getDevice().createCommandEncoder().createRenderPass(() -> "Damascium sky",
				target.getColorTextureView(),
				Optional.empty(), target.getDepthTextureView(), OptionalDouble.empty())) {
			RenderSystem.bindDefaultUniforms(pass);
			Mood.drawSky(pass);
		}
	}
}
