package de.raindancer118.damascium.mixin.world.entity;

import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import de.raindancer118.damascium.ForeignMixins;
import de.raindancer118.damascium.world.SurroundingBlocks;
import de.raindancer118.damascium.world.BlockColliders;
import de.raindancer118.damascium.world.FluidPresence;
import it.unimi.dsi.fastutil.objects.Object2DoubleMap;
import java.util.List;
import java.util.stream.Stream;
import net.minecraft.core.BlockPos;
import net.minecraft.tags.TagKey;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.material.Fluid;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.shapes.VoxelShape;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Mixin(Entity.class)
abstract class EntityMixin {
	/** Not if another mod adds something to run into. */
	@Unique
	private static final boolean damascium$COLLECTS = !ForeignMixins.isChanged(Entity.class, "damascium$collect");

	@Shadow
	protected Object2DoubleMap<TagKey<Fluid>> fluidHeight;

	@Shadow
	public boolean wasOnFire;

	@Shadow
	private int remainingFireTicks;

	@Shadow
	public abstract Level level();

	@Shadow
	public abstract AABB getBoundingBox();

	@Shadow
	public abstract boolean touchingUnloadedChunk();

	@Shadow
	protected abstract int getFireImmuneTicks();

	/**
	 * Without fluids nearby the height is zero and nothing pushes. Every tick begins without heights, so there is hardly ever one to take
	 * back.
	 */
	@Inject(method = "updateFluidHeightAndDoFluidPushing(Lnet/minecraft/tags/TagKey;D)Z", at = @At("HEAD"), cancellable = true)
	private void damascium$stayDry(TagKey<Fluid> fluid, double strength, CallbackInfoReturnable<Boolean> cir) {
		if (FluidPresence.areFarFrom(level(), getBoundingBox())) {
			if (fluidHeight.getDouble(fluid) != 0.0 && !touchingUnloadedChunk()) {
				fluidHeight.put(fluid, 0.0);
			}
			cir.setReturnValue(false);
		}
	}

	@Inject(method = "collectColliders", at = @At("HEAD"), cancellable = true)
	private static void damascium$collect(Entity entity, Level level, List<VoxelShape> others, AABB box,
			CallbackInfoReturnable<List<VoxelShape>> cir) {
		if (damascium$COLLECTS) {
			cir.setReturnValue(BlockColliders.around(level, entity, box, others));
		}
	}

	/** Hardly anything has touched fire lately. Without blocks, nothing burns. */
	@WrapOperation(
			method = "move",
			at = @At(
					value = "INVOKE",
					target = "Lnet/minecraft/world/level/Level;getBlockStatesIfLoaded(Lnet/minecraft/world/phys/AABB;)Ljava/util/stream/Stream;"))
	private Stream<BlockState> damascium$askForFire(Level level, AABB box, Operation<Stream<BlockState>> original) {
		return SurroundingBlocks.asksForFire(wasOnFire, remainingFireTicks, getFireImmuneTicks()) ? original.call(level, box)
				: Stream.empty();
	}

	/** Asks the blocks first and only starts a stream if there is something to find. */
	@WrapOperation(
			method = "isInWall",
			at = @At(
					value = "INVOKE",
					target = "Lnet/minecraft/core/BlockPos;betweenClosedStream(Lnet/minecraft/world/phys/AABB;)Ljava/util/stream/Stream;"))
	private Stream<BlockPos> damascium$blocksAroundEyes(AABB box, Operation<Stream<BlockPos>> original) {
		var pos = new BlockPos.MutableBlockPos();
		for (int x = Mth.floor(box.minX); x <= Mth.floor(box.maxX); x++) {
			for (int y = Mth.floor(box.minY); y <= Mth.floor(box.maxY); y++) {
				for (int z = Mth.floor(box.minZ); z <= Mth.floor(box.maxZ); z++) {
					var state = level().getBlockState(pos.set(x, y, z));
					if (!state.isAir() && state.isSuffocating(level(), pos)) {
						return original.call(box);
					}
				}
			}
		}
		return Stream.empty();
	}
}
