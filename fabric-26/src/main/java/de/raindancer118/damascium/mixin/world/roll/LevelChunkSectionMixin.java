package de.raindancer118.damascium.mixin.world.roll;

import com.llamalad7.mixinextras.injector.ModifyReturnValue;
import com.llamalad7.mixinextras.sugar.Local;
import de.raindancer118.damascium.Version;
import de.raindancer118.damascium.world.RandomTickSections;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.chunk.LevelChunkSection;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** Tells {@link RandomTickSections} when a section may answer differently whether random ticks do something in it. */
@Mixin(LevelChunkSection.class)
abstract class LevelChunkSectionMixin implements RandomTickSections.Section {
	/** Null if the section belongs to no chunk that ticks. */
	@Unique
	private RandomTickSections damascium$owner;

	@Override
	public void damascium$setOwner(RandomTickSections chunk) {
		damascium$owner = chunk;
	}

	/** Only this method and {@code recalcBlockCounts} change the counts that Minecraft answers from. */
	@ModifyReturnValue(
			method = "setBlockState(IIILnet/minecraft/world/level/block/state/BlockState;Z)Lnet/minecraft/world/level/block/state/BlockState;",
			at = @At("RETURN"))
	private BlockState damascium$invalidateOnChange(BlockState before, @Local(argsOnly = true) BlockState now) {
		if (damascium$owner != null && before != now && (before.isRandomlyTicking() != now.isRandomlyTicking()
				|| damascium$doesFluidCount(before) != damascium$doesFluidCount(now))) {
			damascium$owner.invalidate();
		}
		return before;
	}

	/** Every fluid does before 26.1, later on only one that ticks. */
	@Unique
	private static boolean damascium$doesFluidCount(BlockState state) {
		return Version.COUNTS_CALM_FLUIDS ? !state.getFluidState().isEmpty() : state.getFluidState().isRandomlyTicking();
	}

	@Inject(method = "recalcBlockCounts", at = @At("RETURN"))
	private void damascium$invalidateOnRecount(CallbackInfo ci) {
		if (damascium$owner != null) {
			damascium$owner.invalidate();
		}
	}
}
