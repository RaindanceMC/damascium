package de.raindancer118.damascium.mixin.world.entity;

import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import de.raindancer118.damascium.ForeignMixins;
import de.raindancer118.damascium.world.BlockColliders;
import java.util.List;
import java.util.stream.Stream;
import net.minecraft.core.BlockPos;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.shapes.VoxelShape;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/**
 * Leaves out what an entity asks about the blocks around it in every tick, wherever the answer is known: collisions and suffocation.
 */
@Mixin(Entity.class)
abstract class EntityMixin {
	/** False if another mod adds something to run into. */
	@Unique
	private static final boolean damascium$IS_COLLECTING_UNCHANGED = !ForeignMixins.isChanged(Entity.class, "damascium$collect");

	@Shadow
	public abstract Level level();

	@Inject(
			method = {
				"collectCollidersIgnoringWorldBorder(Lnet/minecraft/world/entity/Entity;Lnet/minecraft/world/level/Level;Ljava/util/List;Lnet/minecraft/world/phys/AABB;)Ljava/util/List;",
				"collectColliders(Lnet/minecraft/world/entity/Entity;Lnet/minecraft/world/level/Level;Ljava/util/List;Lnet/minecraft/world/phys/AABB;)Ljava/util/List;"},
			at = @At("HEAD"),
			cancellable = true)
	private static void damascium$collect(Entity entity, Level level, List<VoxelShape> others, AABB box,
			CallbackInfoReturnable<List<VoxelShape>> cir) {
		if (damascium$IS_COLLECTING_UNCHANGED) {
			cir.setReturnValue(BlockColliders.collect(level, entity, box, others));
		}
	}

	/** Asks the blocks in a loop and only makes Minecraft's stream, which compares the shapes, if one of them suffocates. */
	@WrapOperation(
			method = "isInWall",
			at = @At(
					value = "INVOKE",
					target = "Lnet/minecraft/core/BlockPos;betweenClosedStream(Lnet/minecraft/world/phys/AABB;)Ljava/util/stream/Stream;"))
	private Stream<BlockPos> damascium$findSuffocatingFirst(AABB box, Operation<Stream<BlockPos>> original) {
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
