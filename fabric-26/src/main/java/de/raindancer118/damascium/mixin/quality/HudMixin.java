package de.raindancer118.damascium.mixin.quality;

import com.llamalad7.mixinextras.injector.ModifyExpressionValue;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import com.llamalad7.mixinextras.sugar.Local;
import de.raindancer118.damascium.helpers.Crosshair;
import de.raindancer118.damascium.helpers.HeartRim;
import de.raindancer118.damascium.helpers.Readouts;
import de.raindancer118.damascium.ui.Corner;
import de.raindancer118.damascium.ui.SettingsScreen;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.GuiPipeline;
import net.minecraft.client.gui.Hud;
import net.minecraft.resources.Identifier;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/**
 * The crosshair can be another one, and more can be shown than Minecraft does: {@link Corner}, {@link HeartRim} and {@link Readouts}. The
 * settings leave out what would only stand in the way.
 */
@Mixin(Hud.class)
abstract class HudMixin {
	private static final String DRAW = "extractRenderState";
	private static final String CROSSHAIR = "extractCrosshair";

	@Shadow
	private void extractCameraOverlays(GuiGraphicsExtractor graphics) {}

	@WrapOperation(
			method = CROSSHAIR,
			at = @At(
					value = "INVOKE",
					ordinal = 0,
					target = "Lnet/minecraft/client/gui/GuiGraphicsExtractor;blitSprite(Lnet/minecraft/client/gui/GuiPipeline;Lnet/minecraft/resources/Identifier;IIII)V"))
	private void damascium$crosshair(GuiGraphicsExtractor graphics, GuiPipeline pipeline, Identifier sprite, int x, int y, int width,
			int height, Operation<Void> usual) {
		if (!Crosshair.draw(graphics, x + width / 2, y + height / 2)) {
			usual.call(graphics, pipeline, sprite, x, y, width, height);
		}
	}

	/** The bar for the next hit is so far below the middle, plus some more if the crosshair is large. */
	@ModifyExpressionValue(method = CROSSHAIR, at = @At(value = "CONSTANT", ordinal = 0, args = "intValue=16"))
	private int damascium$bar(int below) {
		return below + Crosshair.moreRoom();
	}

	/** Hotbar, chat and whatever other mods show would stick out from under the settings in pieces. */
	@Inject(method = DRAW, at = @At("HEAD"), cancellable = true)
	private void damascium$clearTheWindow(CallbackInfo ci, @Local(argsOnly = true) GuiGraphicsExtractor graphics) {
		if (Minecraft.getInstance().gui.screen() instanceof SettingsScreen) {
			extractCameraOverlays(graphics);
			Corner.draw(graphics);
			ci.cancel();
		} else {
			HeartRim.draw(graphics);
		}
	}

	@Inject(method = DRAW, at = @At("RETURN"))
	private void damascium$corner(CallbackInfo ci, @Local(argsOnly = true) GuiGraphicsExtractor graphics) {
		Corner.draw(graphics);
		Readouts.draw(graphics);
	}
}
