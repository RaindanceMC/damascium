package de.raindancer118.damascium.mixin.create;

import com.simibubi.create.content.fluids.tank.FluidTankBlockEntity;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Accessor;

/** Whether the tank has a window, only then something is drawn in it. */
@Mixin(value = FluidTankBlockEntity.class, remap = false)
public interface FluidTankAccessor {
	@Accessor("window")
	boolean damascium$window();
}
