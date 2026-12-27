package de.raindancer118.damascium.mixin.models;

import de.raindancer118.damascium.models.Subject;
import net.minecraft.client.renderer.entity.state.EntityRenderState;
import net.minecraft.world.entity.Entity;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;

/** Lets the models of packs find the entity that they are drawn for. */
@Mixin(EntityRenderState.class)
abstract class EntityRenderStateMixin implements Subject {
	@Unique
	private Entity damascium$entity;
	@Unique
	private boolean damascium$isOnScreen;

	@Override
	public Entity damascium$entity() {
		return damascium$entity;
	}

	@Override
	public void damascium$setEntity(Entity entity) {
		damascium$entity = entity;
	}

	@Override
	public boolean damascium$isOnScreen() {
		return damascium$isOnScreen;
	}

	@Override
	public void damascium$setOnScreen() {
		damascium$isOnScreen = true;
	}
}
