package de.raindancer118.damascium.mixin.models;

import de.raindancer118.damascium.models.Rig;
import net.minecraft.client.model.geom.ModelPart;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;

/**
 * Lets a part of a model know the {@link Rig} that it was made for. That of a whole model is the one of its root.
 */
@Mixin(ModelPart.class)
abstract class ModelPartMixin implements Rig.Holder {
	@Unique
	private Rig damascium$rig;

	@Override
	public Rig damascium$rig() {
		return damascium$rig;
	}

	@Override
	public void damascium$belong(Rig rig) {
		damascium$rig = rig;
	}
}
