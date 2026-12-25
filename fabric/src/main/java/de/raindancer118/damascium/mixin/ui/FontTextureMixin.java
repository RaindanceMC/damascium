package de.raindancer118.damascium.mixin.ui;

import static org.lwjgl.opengl.GL11C.GL_RED;
import static org.lwjgl.opengl.GL11C.GL_TEXTURE_2D;
import static org.lwjgl.opengl.GL11C.glTexParameteriv;
import static org.lwjgl.opengl.GL33C.GL_TEXTURE_SWIZZLE_RGBA;

import net.minecraft.client.gui.font.FontTexture;
import net.minecraft.client.gui.font.GlyphRenderTypes;
import net.minecraft.client.renderer.texture.AbstractTexture;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/**
 * Smooth letters lie in a texture with only one channel, and Minecraft has a shader of its own to read them. Resource packs that replace it
 * (Coffee GUI does) and shader packs read all four, and the letters would turn red on black. So all four say the same.
 */
@Mixin(FontTexture.class)
abstract class FontTextureMixin extends AbstractTexture {
	@Inject(method = "<init>", at = @At("TAIL"))
	private void damascium$fillAllChannels(GlyphRenderTypes types, boolean isColored, CallbackInfo ci) {
		if (!isColored) {
			bind();
			glTexParameteriv(GL_TEXTURE_2D, GL_TEXTURE_SWIZZLE_RGBA, new int[] {GL_RED, GL_RED, GL_RED, GL_RED});
		}
	}
}
