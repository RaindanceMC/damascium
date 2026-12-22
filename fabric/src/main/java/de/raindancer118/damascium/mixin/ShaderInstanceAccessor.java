package de.raindancer118.damascium.mixin;

import java.util.Map;
import net.minecraft.client.renderer.ShaderInstance;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Accessor;

@Mixin(ShaderInstance.class)
public interface ShaderInstanceAccessor {
	@Accessor("lastProgramId")
	static void damascium$setLastProgram(int id) {
		throw new AssertionError();
	}

	@Accessor("samplerMap")
	Map<String, Object> damascium$samplers();
}
