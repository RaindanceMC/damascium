package de.raindancer118.damascium.mixin;

import com.llamalad7.mixinextras.injector.ModifyReturnValue;
import com.mojang.renderpearl.api.pipeline.ShaderType;
import de.raindancer118.damascium.engine.AdaptedShaders;
import java.io.IOException;
import java.io.UncheckedIOException;
import net.minecraft.resources.Identifier;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;

/** Only Fabric API looks for resources in our file, and Minecraft does not understand them as they are. */
@Mixin(targets = "net.minecraft.client.renderer.ShaderManager$CompilationCache")
abstract class ShaderConfigsMixin {
	@Shadow
	public abstract String getShaderSource(Identifier id, ShaderType type);

	@ModifyReturnValue(method = "getShaderSource", at = @At("RETURN"))
	private String damascium$ours(String source, Identifier id, ShaderType type) {
		if (!id.getNamespace().equals("damascium")) {
			return source;
		}
		if (!id.getPath().equals("core/terrain")) {
			return AdaptedShaders.ours(id.getPath() + (type == ShaderType.VERTEX ? ".vsh" : ".fsh"));
		}
		try {
			return type == ShaderType.VERTEX ? AdaptedShaders.vertex()
					: AdaptedShaders.fragment(getShaderSource(Identifier.withDefaultNamespace("core/terrain"), type));
		} catch (IOException unreadable) {
			throw new UncheckedIOException(unreadable);
		}
	}
}
