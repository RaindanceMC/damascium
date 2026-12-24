package de.raindancer118.damascium.mixin.models;

import de.raindancer118.damascium.models.Rig;
import de.raindancer118.damascium.models.PackModels;
import net.minecraft.client.model.Model;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;

/** Models only have their parts when they are finished, so each one is asked when it is drawn for the first time. */
@Mixin(Model.class)
abstract class ModelMixin implements Rig.Holder {
	@Unique
	private Rig damascium$rig;
	@Unique
	private boolean damascium$isAsked;

	@Override
	public Rig damascium$rig() {
		if (!damascium$isAsked) {
			damascium$belong(PackModels.find((Model) (Object) this));
		}
		return damascium$rig;
	}

	@Override
	public void damascium$belong(Rig rig) {
		damascium$rig = rig;
		damascium$isAsked = true;
	}
}
