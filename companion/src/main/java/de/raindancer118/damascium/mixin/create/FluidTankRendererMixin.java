package de.raindancer118.damascium.mixin.create;

import com.simibubi.create.content.fluids.tank.FluidTankBlockEntity;
import com.simibubi.create.content.fluids.tank.FluidTankRenderer;
import com.simibubi.create.foundation.blockEntity.renderer.SafeBlockEntityRenderer;
import de.raindancer118.damascium.Toggles;
import net.minecraft.world.phys.Vec3;
import org.spongepowered.asm.mixin.Mixin;

/** Skips all blocks of a tank that draw nothing. */
@Mixin(value = FluidTankRenderer.class, remap = false)
abstract class FluidTankRendererMixin extends SafeBlockEntityRenderer<FluidTankBlockEntity> {
	/** Only one block of a tank draws anything, but the light at every block was looked up first. */
	@Override
	public boolean shouldRender(FluidTankBlockEntity tank, Vec3 camera) {
		boolean draws = tank.isController() && (((FluidTankAccessor) tank).damascium$window() || tank.boiler.isActive());
		return (draws || !Toggles.blockEntityCulling) && super.shouldRender(tank, camera);
	}
}
