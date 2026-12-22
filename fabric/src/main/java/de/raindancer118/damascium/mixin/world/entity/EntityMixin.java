package de.raindancer118.damascium.mixin.world.entity;

import de.raindancer118.damascium.world.Around;
import de.raindancer118.damascium.world.Colliders;
import de.raindancer118.damascium.world.Fluids;
import it.unimi.dsi.fastutil.objects.Object2DoubleMap;
import java.util.List;
import java.util.function.Predicate;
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
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.Redirect;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Mixin(Entity.class)
abstract class EntityMixin {
	@Shadow
	protected Object2DoubleMap<TagKey<Fluid>> fluidHeight;

	@Shadow
	public abstract Level level();

	@Shadow
	public abstract AABB getBoundingBox();

	@Shadow
	public abstract boolean touchingUnloadedChunk();

	/** Without fluids nearby only this is left of the original: the height is zero and nothing pushes. */
	@Inject(method = "updateFluidHeightAndDoFluidPushing(Lnet/minecraft/tags/TagKey;D)Z", at = @At("HEAD"), cancellable = true)
	private void damascium$stayDry(TagKey<Fluid> fluid, double strength, CallbackInfoReturnable<Boolean> cir) {
		if (Fluids.areFarFrom(level(), getBoundingBox())) {
			if (!touchingUnloadedChunk()) {
				fluidHeight.put(fluid, 0.0);
			}
			cir.setReturnValue(false);
		}
	}

	@Inject(method = "collectColliders", at = @At("HEAD"), cancellable = true)
	private static void damascium$collect(Entity entity, Level level, List<VoxelShape> others, AABB box, CallbackInfoReturnable<List<VoxelShape>> cir) {
		cir.setReturnValue(Colliders.around(level, entity, box, others));
	}

	@Redirect(method = "move", at = @At(value = "INVOKE", target = "Lnet/minecraft/world/level/Level;getBlockStatesIfLoaded(Lnet/minecraft/world/phys/AABB;)Ljava/util/stream/Stream;"))
	private Stream<BlockState> damascium$withoutStream(Level level, AABB box) {
		return null;
	}

	@Redirect(method = "move", at = @At(value = "INVOKE", target = "Ljava/util/stream/Stream;noneMatch(Ljava/util/function/Predicate;)Z"))
	private boolean damascium$nothingBurns(Stream<BlockState> nothing, Predicate<BlockState> burns) {
		var box = getBoundingBox().deflate(1.0E-6);
		return !level().hasChunksAt(Mth.floor(box.minX), Mth.floor(box.minY), Mth.floor(box.minZ), Mth.floor(box.maxX), Mth.floor(box.maxY), Mth.floor(box.maxZ))
			|| Around.none(level(), box, burns);
	}

	/** Asks the blocks first and only starts a stream if there is something to find. */
	@Redirect(method = "isInWall", at = @At(value = "INVOKE", target = "Lnet/minecraft/core/BlockPos;betweenClosedStream(Lnet/minecraft/world/phys/AABB;)Ljava/util/stream/Stream;"))
	private Stream<BlockPos> damascium$blocksAroundEyes(AABB box) {
		var pos = new BlockPos.MutableBlockPos();
		for (int x = Mth.floor(box.minX); x <= Mth.floor(box.maxX); x++) {
			for (int y = Mth.floor(box.minY); y <= Mth.floor(box.maxY); y++) {
				for (int z = Mth.floor(box.minZ); z <= Mth.floor(box.maxZ); z++) {
					var state = level().getBlockState(pos.set(x, y, z));
					if (!state.isAir() && state.isSuffocating(level(), pos)) {
						return BlockPos.betweenClosedStream(box);
					}
				}
			}
		}
		return Stream.empty();
	}
}
