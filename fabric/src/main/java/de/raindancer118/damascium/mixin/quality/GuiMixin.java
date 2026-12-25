package de.raindancer118.damascium.mixin.quality;

import com.llamalad7.mixinextras.injector.v2.WrapWithCondition;
import com.mojang.blaze3d.systems.RenderSystem;
import de.raindancer118.damascium.Settings;
import de.raindancer118.damascium.helpers.Readouts;
import de.raindancer118.damascium.ui.Corner;
import net.minecraft.client.DeltaTracker;
import net.minecraft.client.gui.Gui;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.resources.ResourceLocation;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** The vignette can be switched off, and more can be shown than Minecraft does: {@link Corner} and {@link Readouts}. */
@Mixin(Gui.class)
abstract class GuiMixin {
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

	@Inject(method = "render", at = @At("RETURN"))
	private void damascium$corner(GuiGraphics graphics, DeltaTracker delta, CallbackInfo ci) {
		Corner.draw(graphics);
		Readouts.draw(graphics);
	}
}
