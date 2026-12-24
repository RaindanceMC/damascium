package de.raindancer118.damascium.duel.mixin;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Pseudo;
import org.spongepowered.asm.mixin.gen.Accessor;

@Pseudo
@Mixin(targets = "de.raindancer118.damascium.shading.LinkedProgram", remap = false)
public interface LinkedAccessor {
	@Accessor(value = "name", remap = false)
	String duel$name();
}
