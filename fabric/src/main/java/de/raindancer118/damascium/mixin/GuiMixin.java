package de.raindancer118.damascium.mixin;

import com.llamalad7.mixinextras.injector.v2.WrapWithCondition;
import com.mojang.blaze3d.systems.RenderSystem;
import de.raindancer118.damascium.engine.Vignette;
import net.minecraft.client.gui.Gui;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.resources.ResourceLocation;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

/** Leaves out the vignette while it is too faint to change any pixel (lemma 17 of docs/PROOF.md). */
@Mixin(Gui.class)
abstract class GuiMixin {
	@WrapWithCondition(
			method = "renderVignette",
			at = @At(
					value = "INVOKE",
					target = "Lnet/minecraft/client/gui/GuiGraphics;blit(Lnet/minecraft/resources/ResourceLocation;IIIFFIIII)V"))
	private boolean damascium$drawIfSeen(GuiGraphics graphics, ResourceLocation texture, int x, int y, int z, float u, float v, int width,
			int height, int textureWidth, int textureHeight) {
		return Vignette.isSeen(RenderSystem.getShaderColor());
	}
}
