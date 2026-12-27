package de.raindancer118.damascium.mixin.shading;

import de.raindancer118.damascium.shading.Numbered;
import net.minecraft.client.renderer.entity.state.EntityRenderState;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;

/** Remembers which number the entity has in the shader pack, because what is drawn no longer knows the entity. */
@Mixin(EntityRenderState.class)
abstract class EntityRenderStateMixin implements Numbered {
	@Unique
	private int damascium$number;

	@Override
	public int damascium$number() {
		return damascium$number;
	}

	@Override
	public void damascium$number(int number) {
		damascium$number = number;
	}
}
