package de.raindancer118.damascium.mixin.world.reach;

import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import de.raindancer118.damascium.ForeignMixins;
import de.raindancer118.damascium.world.ViewEdges;
import de.raindancer118.damascium.world.PlayerReach;
import java.util.function.Consumer;
import net.minecraft.server.level.ChunkMap;
import net.minecraft.server.level.ChunkTrackingView;
import net.minecraft.world.level.ChunkPos;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.ModifyArg;

@Mixin(ChunkMap.class)
abstract class ChunkMapMixin {
	@Unique
	private static final boolean damascium$MINECRAFTS_VIEW = !ForeignMixins.isIn(ChunkTrackingView.class)
			&& !ForeignMixins.isIn(ChunkTrackingView.Positioned.class);
	@Shadow
	@Final
	private ChunkMap.DistanceManager distanceManager;

	@ModifyArg(method = "setServerViewDistance", at = @At(value = "INVOKE", target = "Lnet/minecraft/util/Mth;clamp(III)I"), index = 2)
	private int damascium$further(int most) {
		return Math.max(most, ((PlayerReach.Keeper) distanceManager).damascium$most());
	}

	@WrapOperation(
			method = "applyChunkTrackingView",
			at = @At(
					value = "INVOKE",
					target = "Lnet/minecraft/server/level/ChunkTrackingView;difference(Lnet/minecraft/server/level/ChunkTrackingView;Lnet/minecraft/server/level/ChunkTrackingView;Ljava/util/function/Consumer;Ljava/util/function/Consumer;)V"))
	private void damascium$onlyEdges(ChunkTrackingView from, ChunkTrackingView to, Consumer<ChunkPos> come, Consumer<ChunkPos> go,
			Operation<Void> original) {
		if (damascium$MINECRAFTS_VIEW && from instanceof ChunkTrackingView.Positioned before
				&& to instanceof ChunkTrackingView.Positioned after && before.squareIntersects(after)) {
			ViewEdges.difference(before, after, come, go);
		} else {
			original.call(from, to, come, go);
		}
	}
}
