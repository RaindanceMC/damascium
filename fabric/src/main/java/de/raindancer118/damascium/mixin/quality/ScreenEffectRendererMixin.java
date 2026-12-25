package de.raindancer118.damascium.mixin.quality;

import com.mojang.blaze3d.vertex.PoseStack;
import de.raindancer118.damascium.Settings;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.ScreenEffectRenderer;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** A player who burns sees more of what is behind the flames. */
@Mixin(ScreenEffectRenderer.class)
abstract class ScreenEffectRendererMixin {
	/** That much lower they would be below the picture. */
	private static final float GONE = 0.45F;

	/** Each of the two flames moves the pose once. */
	@Inject(method = "renderFire", at = @At(value = "INVOKE", target = "Lcom/mojang/blaze3d/vertex/PoseStack;translate(FFF)V"))
	private static void damascium$sink(Minecraft game, PoseStack pose, CallbackInfo ci) {
		int height = Settings.get().flamesInView;
		if (height < 100) {
			pose.translate(0, (height / 100F - 1) * GONE, 0);
		}
	}
}
