package de.raindancer118.damascium.engine;

import com.mojang.blaze3d.pipeline.ShaderSource;
import com.mojang.renderpearl.api.pipeline.ShaderType;
import net.minecraft.resources.Identifier;

/**
 * Shaders for the first screen. Resource packs are only read behind it, and until then Minecraft knows nobody's shaders but its own.
 *
 * @param minecrafts what it knows
 */
public record EarlyShaders(ShaderSource minecrafts) implements ShaderSource {
	@Override
	public String getShader(Identifier id, ShaderType type) {
		return id.getNamespace().equals("damascium") ? ShaderTexts.read(id.getPath() + type.getExtension())
				: minecrafts.getShader(id, type);
	}

	@Override
	public CachedIncludeSource getInclude(Identifier id) {
		return minecrafts.getInclude(id);
	}

	@Override
	public void close() {
		minecrafts.close();
	}
}
