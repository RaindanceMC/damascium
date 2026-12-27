package de.raindancer118.damascium.mixin.start;

import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import de.raindancer118.damascium.start.DelayedClimates;
import java.util.List;
import java.util.concurrent.CompletableFuture;
import net.minecraft.util.Util;
import net.minecraft.world.level.biome.Climate;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;

/**
 * Which biome belongs to which climate is sorted into a tree when a world opens, thousands of entries by seven values, on the render
 * thread. Only new chunks look something up in it. So somebody else builds it meanwhile, and whoever comes too early waits for the rest of
 * the work.
 */
@Mixin(Climate.ParameterList.class)
abstract class ClimateListMixin implements DelayedClimates {
	/** Shorter lists are done sooner than handed to another thread. */
	@Unique
	private static final int damascium$MIN_ASYNC_LENGTH = 1000;
	@Unique
	private volatile CompletableFuture<Climate.RTree<?>> damascium$tree;

	@WrapOperation(
			method = "<init>",
			at = @At(
					value = "INVOKE",
					target = "Lnet/minecraft/world/level/biome/Climate$RTree;create(Ljava/util/List;)Lnet/minecraft/world/level/biome/Climate$RTree;"))
	private Climate.RTree<?> damascium$buildAside(List<?> values, Operation<Climate.RTree<?>> original) {
		if (values.size() < damascium$MIN_ASYNC_LENGTH) {
			return original.call(values);
		}
		damascium$tree = CompletableFuture.supplyAsync(() -> original.call(values), Util.backgroundExecutor());
		return null;
	}

	@WrapOperation(
			method = "findValueIndex(Lnet/minecraft/world/level/biome/Climate$TargetPoint;Lnet/minecraft/world/level/biome/Climate$DistanceMetric;)Ljava/lang/Object;",
			at = @At(
					value = "FIELD",
					target = "Lnet/minecraft/world/level/biome/Climate$ParameterList;index:Lnet/minecraft/world/level/biome/Climate$RTree;"))
	private Climate.RTree<?> damascium$treeWhenReady(Climate.ParameterList<?> list, Operation<Climate.RTree<?>> original) {
		return damascium$tree == null ? original.call(list) : damascium$tree();
	}

	@Override
	public Climate.RTree<?> damascium$tree() {
		return damascium$tree.join();
	}
}
