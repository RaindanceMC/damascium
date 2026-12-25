package de.raindancer118.damascium.mixin.quality;

import com.mojang.blaze3d.vertex.PoseStack;
import de.raindancer118.damascium.Settings;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.ScreenEffectRenderer;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** Flames in front of the eyes sink as far as those on blocks are shorter. */
@Mixin(ScreenEffectRenderer.class)
abstract class ScreenEffectRendererMixin {
	/** At this height of the fire they would be below the picture. */
	private static final float GONE = 0.6F;

	/** Each of the two flames moves the pose once. */
	@Inject(method = "renderFire", at = @At(value = "INVOKE", target = "Lcom/mojang/blaze3d/vertex/PoseStack;translate(FFF)V"))
	private static void damascium$sink(Minecraft game, PoseStack pose, CallbackInfo ci) {
		int height = Settings.get().fireHeight;
		if (height < 100) {
			pose.translate(0, (height / 100F - 1) * GONE, 0);
		}
	}
}
