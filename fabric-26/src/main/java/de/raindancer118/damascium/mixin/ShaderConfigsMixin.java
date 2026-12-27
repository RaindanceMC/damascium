package de.raindancer118.damascium.mixin;

import com.llamalad7.mixinextras.injector.ModifyReturnValue;
import com.mojang.renderpearl.api.pipeline.ShaderType;
import de.raindancer118.damascium.engine.ShaderEdits;
import net.minecraft.client.renderer.ShaderManager;
import net.minecraft.resources.Identifier;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;

/** Without Fabric API nobody looks for shaders in our file. */
@Mixin(ShaderManager.Configs.class)
abstract class ShaderConfigsMixin {
	@Shadow
	public abstract String getShader(Identifier id, ShaderType type);

	@ModifyReturnValue(method = "getShader", at = @At("RETURN"))
	private String damascium$edit(String source, Identifier id, ShaderType type) {
		return ShaderEdits.edit(source, id, type, this::getShader);
	}
}
