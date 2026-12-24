package de.raindancer118.damascium.mixin.iris;

import net.irisshaders.iris.gl.blending.BlendMode;
import net.irisshaders.iris.gl.blending.BlendModeOverride;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Accessor;

/** How a shader pack blends a program. */
@Mixin(value = BlendModeOverride.class, remap = false)
public interface BlendOverrideAccessor {
	/** Null if the pack turns blending off. */
	@Accessor("blendMode")
	BlendMode damascium$mode();
}
