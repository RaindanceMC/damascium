package de.raindancer118.damascium.mixin.batch;

import de.raindancer118.damascium.batch.Recording;
import net.minecraft.world.level.block.entity.BlockEntity;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;

@Mixin(BlockEntity.class)
abstract class BlockEntityMixin implements Recording.Holder {
	@Unique
	private Recording damascium$recording;

	@Override
	public Recording damascium$recording() {
		return damascium$recording;
	}

	@Override
	public void damascium$remember(Recording recording) {
		damascium$recording = recording;
	}
}
