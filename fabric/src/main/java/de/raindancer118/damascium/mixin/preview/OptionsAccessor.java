package de.raindancer118.damascium.mixin.preview;

import net.minecraft.client.Options;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Accessor;

@Mixin(Options.class)
public interface OptionsAccessor {
	@Accessor("serverRenderDistance")
	int damascium$serverRenderDistance();
}
