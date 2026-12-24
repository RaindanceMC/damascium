package de.raindancer118.damascium.mixin.world.roll;

import com.llamalad7.mixinextras.injector.ModifyReturnValue;
import com.llamalad7.mixinextras.sugar.Local;
import de.raindancer118.damascium.world.RandomTickSections;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.chunk.LevelChunkSection;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(LevelChunkSection.class)
abstract class LevelChunkSectionMixin implements RandomTickSections.Section {
	/** Null while nobody ticks it. */
	@Unique
	private RandomTickSections damascium$chunk;

	@Override
	public void damascium$isIn(RandomTickSections chunk) {
		damascium$chunk = chunk;
	}

	/** Only these two change the numbers that Minecraft counts. */
	@ModifyReturnValue(
			method = "setBlockState(IIILnet/minecraft/world/level/block/state/BlockState;Z)Lnet/minecraft/world/level/block/state/BlockState;",
			at = @At("RETURN"))
	private BlockState damascium$tell(BlockState before, @Local(argsOnly = true) BlockState now) {
		if (damascium$chunk != null && before != now && (before.isRandomlyTicking() != now.isRandomlyTicking()
				|| before.getFluidState().isEmpty() != now.getFluidState().isEmpty())) {
			damascium$chunk.change();
		}
		return before;
	}

	@Inject(method = "recalcBlockCounts", at = @At("RETURN"))
	private void damascium$tellAboutAll(CallbackInfo ci) {
		if (damascium$chunk != null) {
			damascium$chunk.change();
		}
	}
}
