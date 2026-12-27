package de.raindancer118.damascium.mixin.memory;

import de.raindancer118.damascium.memory.BlockCaches;
import de.raindancer118.damascium.memory.ShapePool;
import net.minecraft.world.level.block.state.BlockBehaviour;
import net.minecraft.world.phys.shapes.VoxelShape;
import org.jspecify.annotations.Nullable;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** Lets block states share equal caches, see {@link BlockCaches}. */
@Mixin(BlockBehaviour.BlockStateBase.class)
abstract class BlockStateBaseMixin {
	@Shadow
	private BlockBehaviour.BlockStateBase.@Nullable Cache cache;
	@Shadow
	private VoxelShape occlusionShape;
	@Shadow
	private VoxelShape[] occlusionShapesByFace;

	@Inject(method = "initCache", at = @At("RETURN"))
	private void damascium$share(CallbackInfo ci) {
		if (cache != null) {
			cache = BlockCaches.intern(cache);
		}
		occlusionShape = ShapePool.intern(occlusionShape);
		occlusionShapesByFace = BlockCaches.intern(occlusionShapesByFace);
	}
}
