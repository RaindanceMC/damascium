package de.raindancer118.damascium.mixin;

import java.util.Map;
import net.minecraft.client.renderer.ShaderInstance;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Accessor;

/**
 * Which program Minecraft believes to be active, to correct it after the engine has used one of its own, and which textures a program
 * reads.
 */
@Mixin(ShaderInstance.class)
public interface ShaderInstanceAccessor {
	@Accessor("lastProgramId")
	static void damascium$setLastProgram(int id) {
		throw new AssertionError();
	}

	@Accessor("samplerMap")
	Map<String, Object> damascium$samplers();
}
