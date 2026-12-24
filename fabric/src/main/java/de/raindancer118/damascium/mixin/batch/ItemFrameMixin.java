package de.raindancer118.damascium.mixin.batch;

import de.raindancer118.damascium.batch.ItemFrames;
import net.minecraft.world.entity.decoration.ItemFrame;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;

/** Lets each item frame keep its tapes, see {@link ItemFrames}. */
@Mixin(ItemFrame.class)
abstract class ItemFrameMixin implements ItemFrames.Holder {
	@Unique
	private ItemFrames.Tape[] damascium$tapes;

	@Override
	public ItemFrames.Tape[] damascium$tapes() {
		if (damascium$tapes == null) {
			damascium$tapes = new ItemFrames.Tape[2];
		}
		return damascium$tapes;
	}
}
