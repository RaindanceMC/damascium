package de.raindancer118.damascium.mixin.preview;

import net.minecraft.world.level.block.entity.BeaconBlockEntity;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Accessor;

/** Lets the beacon of the preview shine without a pyramid that Minecraft would have to find first. */
@Mixin(BeaconBlockEntity.class)
public interface BeaconBlockEntityAccessor {
	@Accessor("levels")
	void damascium$levels(int levels);
}
