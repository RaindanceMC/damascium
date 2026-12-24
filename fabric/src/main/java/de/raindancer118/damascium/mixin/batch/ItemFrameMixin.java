package de.raindancer118.damascium.mixin.batch;

import de.raindancer118.damascium.batch.Hung;
import net.minecraft.world.entity.decoration.ItemFrame;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;

@Mixin(ItemFrame.class)
abstract class ItemFrameMixin implements Hung.Holder {
	@Unique
	private Hung.Tape[] damascium$tapes;

	@Override
	public Hung.Tape[] damascium$tapes() {
		if (damascium$tapes == null) {
			damascium$tapes = new Hung.Tape[2];
		}
		return damascium$tapes;
	}
}
