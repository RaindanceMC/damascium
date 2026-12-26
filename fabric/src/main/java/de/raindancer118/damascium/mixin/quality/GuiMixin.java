package de.raindancer118.damascium.mixin.quality;

import com.llamalad7.mixinextras.injector.ModifyExpressionValue;
import com.llamalad7.mixinextras.injector.v2.WrapWithCondition;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import com.mojang.blaze3d.systems.RenderSystem;
import de.raindancer118.damascium.Settings;
import de.raindancer118.damascium.helpers.Crosshair;
import de.raindancer118.damascium.helpers.HeartRim;
import de.raindancer118.damascium.helpers.Readouts;
import de.raindancer118.damascium.ui.Corner;
import de.raindancer118.damascium.ui.SettingsScreen;
import net.minecraft.client.DeltaTracker;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Gui;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.resources.ResourceLocation;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/**
 * The vignette can be switched off, the crosshair can be another one, and more can be shown than Minecraft does: {@link Corner},
 * {@link HeartRim} and {@link Readouts}. The settings leave out what would only stand in the way.
 */
@Mixin(Gui.class)
abstract class GuiMixin {
	@Shadow
	private void renderCameraOverlays(GuiGraphics graphics, DeltaTracker delta) {}

	/** The red warning of the world border stays. */
	@WrapWithCondition(
			method = "renderVignette",
			at = @At(
					value = "INVOKE",
					target = "Lnet/minecraft/client/gui/GuiGraphics;blit(Lnet/minecraft/resources/ResourceLocation;IIIFFIIII)V"))
	private boolean damascium$vignette(GuiGraphics graphics, ResourceLocation texture, int x, int y, int z, float u, float v, int width,
			int height, int textureWidth, int textureHeight) {
		var color = RenderSystem.getShaderColor();
		return Settings.get().vignette || color[0] < color[1];
	}

	@WrapOperation(
			method = "renderCrosshair",
			at = @At(
					value = "INVOKE",
					ordinal = 0,
					target = "Lnet/minecraft/client/gui/GuiGraphics;blitSprite(Lnet/minecraft/resources/ResourceLocation;IIII)V"))
	private void damascium$crosshair(GuiGraphics graphics, ResourceLocation sprite, int x, int y, int width, int height,
			Operation<Void> usual) {
		if (!Crosshair.draw(graphics, x + width / 2, y + height / 2)) {
			usual.call(graphics, sprite, x, y, width, height);
		}
	}

	/** The bar for the next hit is so far below the middle, plus some more if the crosshair is large. */
	@ModifyExpressionValue(method = "renderCrosshair", at = @At(value = "CONSTANT", ordinal = 0, args = "intValue=16"))
	private int damascium$bar(int below) {
		return below + Crosshair.moreRoom();
	}

	/** Hotbar, chat and whatever other mods show would stick out from under the settings in pieces. */
	@Inject(method = "render", at = @At("HEAD"), cancellable = true)
	private void damascium$clearTheWindow(GuiGraphics graphics, DeltaTracker delta, CallbackInfo ci) {
		if (Minecraft.getInstance().screen instanceof SettingsScreen) {
			RenderSystem.enableDepthTest();
			renderCameraOverlays(graphics, delta);
			RenderSystem.disableDepthTest();
			Corner.draw(graphics);
			ci.cancel();
		} else {
			HeartRim.draw(graphics);
		}
	}

	@Inject(method = "render", at = @At("RETURN"))
	private void damascium$corner(GuiGraphics graphics, DeltaTracker delta, CallbackInfo ci) {
		Corner.draw(graphics);
		Readouts.draw(graphics);
	}
}
