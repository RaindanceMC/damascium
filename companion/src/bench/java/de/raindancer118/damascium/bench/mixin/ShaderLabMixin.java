package de.raindancer118.damascium.bench.mixin;

import com.llamalad7.mixinextras.injector.ModifyReturnValue;
import com.llamalad7.mixinextras.sugar.Local;
import de.raindancer118.damascium.bench.ShaderLab;
import java.util.Map;
import net.irisshaders.iris.pipeline.transform.PatchShaderType;
import net.irisshaders.iris.pipeline.transform.TransformPatcher;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

/** Lets experiments change the shaders of a pack. */
@Mixin(value = TransformPatcher.class, remap = false)
abstract class ShaderLabMixin {
	@ModifyReturnValue(method = "transform", at = @At("RETURN"))
	private static Map<PatchShaderType, String> bench$edit(Map<PatchShaderType, String> shaders,
			@Local(argsOnly = true, ordinal = 0) String name) {
		return ShaderLab.edit(name, shaders);
	}
}
