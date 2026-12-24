package de.raindancer118.damascium.mixin.create;

import com.simibubi.create.content.fluids.tank.FluidTankBlockEntity;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Accessor;

@Mixin(value = FluidTankBlockEntity.class, remap = false)
public interface FluidTankAccessor {
	@Accessor("window")
	boolean damascium$window();
}
