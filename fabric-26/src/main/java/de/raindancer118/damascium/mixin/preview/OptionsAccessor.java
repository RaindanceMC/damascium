package de.raindancer118.damascium.mixin.preview;

import net.minecraft.client.Options;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Accessor;

/** The render distance the server allows. The preview is not bound by it, so it is set aside while the preview is drawn. */
@Mixin(Options.class)
public interface OptionsAccessor {
	@Accessor("serverRenderDistance")
	int damascium$serverRenderDistance();
}
