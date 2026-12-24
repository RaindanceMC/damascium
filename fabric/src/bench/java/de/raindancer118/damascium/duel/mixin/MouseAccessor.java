package de.raindancer118.damascium.duel.mixin;

import net.minecraft.client.MouseHandler;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Accessor;

/** Lets {@link Show} rest the mouse somewhere. */
@Mixin(MouseHandler.class)
public interface MouseAccessor {
	@Accessor("xpos")
	void duel$x(double pixels);

	@Accessor("ypos")
	void duel$y(double pixels);
}
