package de.raindancer118.damascium.mixin.world.reach;

import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import de.raindancer118.damascium.ForeignMixins;
import de.raindancer118.damascium.world.PlayerReach;
import de.raindancer118.damascium.world.PlayerTickets;
import net.minecraft.core.SectionPos;
import net.minecraft.server.level.ChunkTaskDispatcher;
import net.minecraft.server.level.ChunkTaskPriorityQueue;
import net.minecraft.server.level.DistanceManager;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.server.level.ThrottlingChunkTaskDispatcher;
import net.minecraft.world.level.ChunkPos;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/**
 * Replaces the tracker that hands out the tickets around players by {@link PlayerTickets}, unless another mod changes it or its queue.
 */
@Mixin(DistanceManager.class)
abstract class DistanceManagerMixin implements PlayerReach.Keeper {
	@Unique
	private static final boolean damascium$IS_QUEUE_UNCHANGED = !ForeignMixins.isIn(DistanceManager.PlayerTicketTracker.class)
			&& !ForeignMixins.isIn(DistanceManager.FixedPlayerDistanceChunkTracker.class)
			&& !ForeignMixins.isIn(ChunkTaskPriorityQueue.class) && !ForeignMixins.isIn(ChunkTaskDispatcher.class)
			&& !ForeignMixins.isIn(ThrottlingChunkTaskDispatcher.class);
	/** Null if Minecraft's tracker does the work. */
	@Unique
	private PlayerTickets damascium$tickets;

	@Inject(method = "<init>", at = @At("RETURN"))
	private void damascium$createTickets(CallbackInfo ci) {
		if (damascium$IS_QUEUE_UNCHANGED) {
			damascium$tickets = new PlayerTickets((DistanceManager) (Object) this);
		}
	}

	@Override
	public int damascium$maxDistance() {
		return damascium$IS_QUEUE_UNCHANGED ? PlayerReach.MAX_DISTANCE : PlayerReach.VANILLA_MAX_DISTANCE;
	}

	@Override
	public void damascium$viewDistanceChanged(ServerPlayer player) {
		damascium$markChanged(player.getLastSectionPos());
	}

	@Inject(method = {"addPlayer", "removePlayer"}, at = @At("TAIL"))
	private void damascium$playersChanged(SectionPos section, ServerPlayer player, CallbackInfo ci) {
		damascium$markChanged(section);
	}

	@Unique
	private void damascium$markChanged(SectionPos section) {
		if (damascium$tickets != null) {
			damascium$tickets.markChanged(ChunkPos.pack(section.x(), section.z()));
		}
	}

	@WrapOperation(
			method = {"addPlayer", "removePlayer"},
			at = @At(value = "INVOKE", target = "Lnet/minecraft/server/level/DistanceManager$PlayerTicketTracker;update(JIZ)V"))
	private void damascium$skipTracker(DistanceManager.PlayerTicketTracker tracker, long chunk, int level, boolean isCloser,
			Operation<Void> update) {
		if (damascium$tickets == null) {
			update.call(tracker, chunk, level, isCloser);
		}
	}

	@WrapOperation(
			method = "updatePlayerTickets",
			at = @At(value = "INVOKE", target = "Lnet/minecraft/server/level/DistanceManager$PlayerTicketTracker;updateViewDistance(I)V"))
	private void damascium$setViewDistance(DistanceManager.PlayerTicketTracker tracker, int viewDistance, Operation<Void> update) {
		if (damascium$tickets == null) {
			update.call(tracker, viewDistance);
		} else {
			damascium$tickets.setViewDistance(viewDistance);
		}
	}

	@WrapOperation(
			method = "runAllUpdates",
			at = @At(value = "INVOKE", target = "Lnet/minecraft/server/level/DistanceManager$PlayerTicketTracker;runAllUpdates()V"))
	private void damascium$updateTickets(DistanceManager.PlayerTicketTracker tracker, Operation<Void> run) {
		if (damascium$tickets == null) {
			run.call(tracker);
		} else {
			damascium$tickets.update();
		}
	}
}
