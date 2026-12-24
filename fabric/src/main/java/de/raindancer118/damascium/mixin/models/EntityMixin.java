package de.raindancer118.damascium.mixin.models;

import de.raindancer118.damascium.models.Memory;
import net.minecraft.world.entity.Entity;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;

@Mixin(Entity.class)
abstract class EntityMixin implements Memory.Holder {
	@Unique
	private Memory damascium$memory;

	@Override
	public Memory damascium$memory() {
		return damascium$memory;
	}

	@Override
	public void damascium$remember(Memory memory) {
		damascium$memory = memory;
	}
}
