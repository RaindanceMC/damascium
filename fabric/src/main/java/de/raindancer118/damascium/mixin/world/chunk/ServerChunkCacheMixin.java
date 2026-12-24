package de.raindancer118.damascium.mixin.world.chunk;

import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import com.llamalad7.mixinextras.sugar.Local;
import de.raindancer118.damascium.world.RecentChunks;
import net.minecraft.server.level.ChunkHolder;
import net.minecraft.server.level.ChunkLevel;
import net.minecraft.server.level.DistanceManager;
import net.minecraft.server.level.FullChunkStatus;
import net.minecraft.server.level.ServerChunkCache;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.chunk.ChunkAccess;
import net.minecraft.world.level.chunk.LevelChunk;
import net.minecraft.world.level.chunk.status.ChunkStatus;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/**
 * Answers most questions for a chunk from {@link RecentChunks}, without a new ticket and without waiting for a chunk that is already there.
 */
@Mixin(ServerChunkCache.class)
abstract class ServerChunkCacheMixin implements RecentChunks.Keeper {
	/** Blocks tick in chunks up to this level. */
	@Unique
	private static final int damascium$TICKING_LEVEL = ChunkLevel.byStatus(FullChunkStatus.BLOCK_TICKING);
	@Shadow
	@Final
	Thread mainThread;
	@Shadow
	@Final
	private DistanceManager distanceManager;
	@Unique
	private final RecentChunks damascium$recentChunks = new RecentChunks();
	@Unique
	private int damascium$version;

	@Shadow
	private ChunkHolder getVisibleChunkIfPresent(long key) {
		throw new AssertionError();
	}

	@Override
	public LevelChunk damascium$getTicking(long key) {
		var recent = damascium$recentChunks.get(key, distanceManager.ticketTickCounter);
		if (recent != null) {
			return recent;
		}
		var holder = getVisibleChunkIfPresent(key);
		if (holder == null || holder.getTicketLevel() > damascium$TICKING_LEVEL
				|| !(holder.getChunkIfPresent(ChunkStatus.FULL) instanceof LevelChunk chunk)) {
			return null;
		}
		damascium$recentChunks.put(key, chunk, distanceManager.ticketTickCounter);
		return chunk;
	}

	@Override
	public int damascium$version() {
		return damascium$version;
	}

	@Override
	public void damascium$putRecent(LevelChunk chunk) {
		damascium$recentChunks.put(chunk.getPos().toLong(), chunk, distanceManager.ticketTickCounter);
	}

	@Inject(method = "getChunk", at = @At("HEAD"), cancellable = true)
	private void damascium$getRecent(int x, int z, ChunkStatus status, boolean create, CallbackInfoReturnable<ChunkAccess> cir) {
		if (status == ChunkStatus.FULL && Thread.currentThread() == mainThread) {
			var chunk = damascium$getTicking(ChunkPos.asLong(x, z));
			if (chunk != null) {
				cir.setReturnValue(chunk);
			}
		}
	}

	@Inject(method = "getChunkNow", at = @At("HEAD"), cancellable = true)
	private void damascium$getRecentNow(int x, int z, CallbackInfoReturnable<LevelChunk> cir) {
		if (Thread.currentThread() == mainThread) {
			var chunk = damascium$recentChunks.get(ChunkPos.asLong(x, z), distanceManager.ticketTickCounter);
			if (chunk != null) {
				cir.setReturnValue(chunk);
			}
		}
	}

	/** Minecraft has just given this chunk its ticket for this tick, so it can be handed out again. */
	@WrapOperation(
			method = "getChunk",
			at = @At(
					value = "INVOKE",
					target = "Lnet/minecraft/server/level/ServerChunkCache;storeInCache(JLnet/minecraft/world/level/chunk/ChunkAccess;Lnet/minecraft/world/level/chunk/status/ChunkStatus;)V"))
	private void damascium$storeRecent(ServerChunkCache self, long key, ChunkAccess chunk, ChunkStatus status, Operation<Void> store,
			@Local(argsOnly = true) boolean create) {
		store.call(self, key, chunk, status);
		if (create && status == ChunkStatus.FULL && chunk instanceof LevelChunk full) {
			damascium$recentChunks.put(key, full, distanceManager.ticketTickCounter);
		}
	}

	@Inject(method = "clearCache", at = @At("HEAD"))
	private void damascium$clearRecent(CallbackInfo ci) {
		damascium$version++;
		damascium$recentChunks.clear();
	}
}
