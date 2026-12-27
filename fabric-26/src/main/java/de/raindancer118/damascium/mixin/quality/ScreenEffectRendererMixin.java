package de.raindancer118.damascium.mixin.quality;

import com.llamalad7.mixinextras.injector.wrapmethod.WrapMethod;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.mojang.blaze3d.vertex.PoseStack;
import de.raindancer118.damascium.Settings;
import net.minecraft.client.renderer.ScreenEffectRenderer;
import net.minecraft.client.renderer.SubmitNodeCollector;
import net.minecraft.client.renderer.texture.TextureAtlasSprite;
import org.spongepowered.asm.mixin.Mixin;

/** A player who burns sees more of what is behind the flames. */
@Mixin(ScreenEffectRenderer.class)
abstract class ScreenEffectRendererMixin {
	/** That much lower they would be below the picture. */
	private static final float GONE = 0.45F;

	@WrapMethod(method = "submitFire")
	private static void damascium$sink(PoseStack pose, SubmitNodeCollector to, TextureAtlasSprite flames, Operation<Void> submit) {
		int height = Settings.get().flamesInView;
		if (height == 100) {
			submit.call(pose, to, flames);
			return;
		}
		pose.pushPose();
		pose.translate(0, (height / 100F - 1) * GONE, 0);
		submit.call(pose, to, flames);
		pose.popPose();
	}
}
