package de.raindancer118.damascium.effects;

import com.mojang.blaze3d.platform.GlStateManager;
import com.mojang.blaze3d.platform.NativeImage;
import com.mojang.blaze3d.systems.RenderSystem;
import java.util.HashMap;
import java.util.Map;
import net.minecraft.client.Minecraft;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.entity.LivingEntity;
import org.lwjgl.opengl.GL11C;
import org.lwjgl.opengl.GL13C;

/** The colors that mobs have, from their textures. */
final class MobColors {
	private static final int LARGEST_TEXTURE = 1024 * 1024;
	private static final int[] UNKNOWN = {0xD8D8D8};

	private static final Map<ResourceLocation, int[]> COLORS = new HashMap<>();

	private MobColors() {}

	static int[] of(LivingEntity mob) {
		var texture = Minecraft.getInstance().getEntityRenderDispatcher().getRenderer(mob).getTextureLocation(mob);
		return texture == null ? UNKNOWN : COLORS.computeIfAbsent(texture, MobColors::read);
	}

	/** Asks the graphics card, because skins and the textures of some mods are nowhere else. */
	private static int[] read(ResourceLocation texture) {
		RenderSystem.activeTexture(GL13C.GL_TEXTURE0);
		RenderSystem.bindTexture(Minecraft.getInstance().getTextureManager().getTexture(texture).getId());
		int width = GlStateManager._getTexLevelParameter(GL11C.GL_TEXTURE_2D, 0, GL11C.GL_TEXTURE_WIDTH);
		int height = GlStateManager._getTexLevelParameter(GL11C.GL_TEXTURE_2D, 0, GL11C.GL_TEXTURE_HEIGHT);
		if (width <= 0 || height <= 0 || width * height > LARGEST_TEXTURE) {
			return UNKNOWN;
		}
		try (var image = new NativeImage(width, height, false)) {
			image.downloadTexture(0, false);
			return Paint.pick(image, width, height, 4 * Paint.SHADES);
		}
	}

	/** Other resource packs, or another world with other skins. */
	static void forget() {
		COLORS.clear();
	}
}
