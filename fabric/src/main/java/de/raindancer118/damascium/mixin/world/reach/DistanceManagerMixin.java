package de.raindancer118.damascium.mixin.world.reach;

import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import de.raindancer118.damascium.Foreign;
import de.raindancer118.damascium.world.Reach;
import de.raindancer118.damascium.world.Tickets;
import net.minecraft.core.SectionPos;
import net.minecraft.server.level.ChunkTaskPriorityQueue;
import net.minecraft.server.level.ChunkTaskPriorityQueueSorter;
import net.minecraft.server.level.DistanceManager;
import net.minecraft.server.level.ServerPlayer;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(DistanceManager.class)
abstract class DistanceManagerMixin implements Reach.Keeper {
	@Unique
	private static final boolean damascium$MINECRAFTS = !Foreign.isIn(DistanceManager.PlayerTicketTracker.class) && !Foreign.isIn(DistanceManager.FixedPlayerDistanceChunkTracker.class)
		&& !Foreign.isIn(ChunkTaskPriorityQueue.class) && !Foreign.isIn(ChunkTaskPriorityQueueSorter.class);
	/** Null if another mod has a say in it. */
	@Unique
	private Tickets damascium$tickets;

	@Inject(method = "<init>", at = @At("RETURN"))
	private void damascium$make(CallbackInfo ci) {
		if (damascium$MINECRAFTS) {
			damascium$tickets = new Tickets((DistanceManager) (Object) this);
		}
	}

	@Override
	public int damascium$most() {
		return damascium$MINECRAFTS ? Reach.MOST : Reach.MINECRAFTS;
	}

	@Override
	public void damascium$look(ServerPlayer player) {
		damascium$touch(player.getLastSectionPos());
	}

	@Inject(method = {"addPlayer", "removePlayer"}, at = @At("TAIL"))
	private void damascium$comeOrGo(SectionPos place, ServerPlayer player, CallbackInfo ci) {
		damascium$touch(place);
	}

	@Unique
	private void damascium$touch(SectionPos place) {
		if (damascium$tickets != null) {
			damascium$tickets.touch(place.chunk().toLong());
		}
	}

	@WrapOperation(method = {"addPlayer", "removePlayer"}, at = @At(value = "INVOKE", target = "Lnet/minecraft/server/level/DistanceManager$PlayerTicketTracker;update(JIZ)V"))
	private void damascium$noSteps(DistanceManager.PlayerTicketTracker tracker, long chunk, int level, boolean isCloser, Operation<Void> update) {
		if (damascium$tickets == null) {
			update.call(tracker, chunk, level, isCloser);
		}
	}

	@WrapOperation(method = "updatePlayerTickets", at = @At(value = "INVOKE", target = "Lnet/minecraft/server/level/DistanceManager$PlayerTicketTracker;updateViewDistance(I)V"))
	private void damascium$see(DistanceManager.PlayerTicketTracker tracker, int viewDistance, Operation<Void> update) {
		if (damascium$tickets == null) {
			update.call(tracker, viewDistance);
		} else {
			damascium$tickets.setViewDistance(viewDistance);
		}
	}

	@WrapOperation(method = "runAllUpdates", at = @At(value = "INVOKE", target = "Lnet/minecraft/server/level/DistanceManager$PlayerTicketTracker;runAllUpdates()V"))
	private void damascium$onlyEdges(DistanceManager.PlayerTicketTracker tracker, Operation<Void> run) {
		if (damascium$tickets == null) {
			run.call(tracker);
		} else {
			damascium$tickets.update();
		}
	}
}
