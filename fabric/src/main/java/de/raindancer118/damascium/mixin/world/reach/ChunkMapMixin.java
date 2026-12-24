package de.raindancer118.damascium.mixin.world.reach;

import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import de.raindancer118.damascium.ForeignMixins;
import de.raindancer118.damascium.world.PlayerReach;
import de.raindancer118.damascium.world.ViewEdges;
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

/** Allows view distances of more than 32 chunks and finds the chunks that come into view with {@link ViewEdges}. */
@Mixin(ChunkMap.class)
abstract class ChunkMapMixin {
	@Unique
	private static final boolean damascium$IS_VIEW_UNCHANGED = !ForeignMixins.isIn(ChunkTrackingView.class)
			&& !ForeignMixins.isIn(ChunkTrackingView.Positioned.class);
	@Shadow
	@Final
	private ChunkMap.DistanceManager distanceManager;

	@ModifyArg(method = "setServerViewDistance", at = @At(value = "INVOKE", target = "Lnet/minecraft/util/Mth;clamp(III)I"), index = 2)
	private int damascium$raiseLimit(int most) {
		return Math.max(most, ((PlayerReach.Keeper) distanceManager).damascium$maxDistance());
	}

	@WrapOperation(
			method = "applyChunkTrackingView",
			at = @At(
					value = "INVOKE",
					target = "Lnet/minecraft/server/level/ChunkTrackingView;difference(Lnet/minecraft/server/level/ChunkTrackingView;Lnet/minecraft/server/level/ChunkTrackingView;Ljava/util/function/Consumer;Ljava/util/function/Consumer;)V"))
	private void damascium$onlyEdges(ChunkTrackingView from, ChunkTrackingView to, Consumer<ChunkPos> onEnter, Consumer<ChunkPos> onLeave,
			Operation<Void> original) {
		if (damascium$IS_VIEW_UNCHANGED && from instanceof ChunkTrackingView.Positioned before
				&& to instanceof ChunkTrackingView.Positioned after && before.squareIntersects(after)) {
			ViewEdges.difference(before, after, onEnter, onLeave);
		} else {
			original.call(from, to, onEnter, onLeave);
		}
	}
}
