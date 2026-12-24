package de.raindancer118.damascium.duel.check.mixin;

import de.raindancer118.damascium.duel.check.Compare;
import de.raindancer118.damascium.world.BlockColliders;
import java.util.List;
import java.util.Optional;
import net.minecraft.core.BlockPos;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.level.CollisionGetter;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.shapes.VoxelShape;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/** What an entity bumps into and what it stands on. */
@Mixin(value = BlockColliders.class, remap = false)
abstract class BlockCollidersCheck {
	@Inject(method = "collect", at = @At("RETURN"))
	private static void duel$around(CollisionGetter level, Entity entity, AABB box, List<VoxelShape> others,
			CallbackInfoReturnable<List<VoxelShape>> cir) {
		Compare.around(level, entity, box, others, cir.getReturnValue());
	}

	@Inject(method = "findSupporting", at = @At("RETURN"))
	private static void duel$supporting(CollisionGetter level, Entity entity, AABB box,
			CallbackInfoReturnable<Optional<BlockPos>> cir) {
		Compare.supporting(level, entity, box, cir.getReturnValue());
	}
}
