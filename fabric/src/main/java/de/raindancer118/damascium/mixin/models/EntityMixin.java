package de.raindancer118.damascium.mixin.models;

import de.raindancer118.damascium.models.Memory;
import net.minecraft.world.entity.Entity;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;

/** Gives each entity a place for what the animations of its models remember. It goes away together with the entity. */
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
