package de.raindancer118.damascium.mixin.world.chunk;

import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import com.llamalad7.mixinextras.sugar.Local;
import de.raindancer118.damascium.world.Recent;
import net.minecraft.server.level.DistanceManager;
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

@Mixin(ServerChunkCache.class)
abstract class ServerChunkCacheMixin {
	@Shadow
	@Final
	Thread mainThread;
	@Shadow
	@Final
	private DistanceManager distanceManager;
	@Unique
	private final Recent damascium$recent = new Recent();

	@Inject(method = "getChunk", at = @At("HEAD"), cancellable = true)
	private void damascium$remember(int x, int z, ChunkStatus status, boolean create, CallbackInfoReturnable<ChunkAccess> cir) {
		if (status == ChunkStatus.FULL && Thread.currentThread() == mainThread) {
			var chunk = damascium$recent.get(ChunkPos.asLong(x, z), distanceManager.ticketTickCounter);
			if (chunk != null) {
				cir.setReturnValue(chunk);
			}
		}
	}

	@Inject(method = "getChunkNow", at = @At("HEAD"), cancellable = true)
	private void damascium$rememberNow(int x, int z, CallbackInfoReturnable<LevelChunk> cir) {
		if (Thread.currentThread() == mainThread) {
			var chunk = damascium$recent.get(ChunkPos.asLong(x, z), distanceManager.ticketTickCounter);
			if (chunk != null) {
				cir.setReturnValue(chunk);
			}
		}
	}

	/** Only what has just got its ticket for this tick, see the theorem. */
	@WrapOperation(method = "getChunk", at = @At(value = "INVOKE", target = "Lnet/minecraft/server/level/ServerChunkCache;storeInCache(JLnet/minecraft/world/level/chunk/ChunkAccess;Lnet/minecraft/world/level/chunk/status/ChunkStatus;)V"))
	private void damascium$learn(ServerChunkCache self, long name, ChunkAccess chunk, ChunkStatus status, Operation<Void> store, @Local(argsOnly = true) boolean create) {
		store.call(self, name, chunk, status);
		if (create && status == ChunkStatus.FULL && chunk instanceof LevelChunk full) {
			damascium$recent.put(name, full, distanceManager.ticketTickCounter);
		}
	}

	@Inject(method = "clearCache", at = @At("HEAD"))
	private void damascium$forget(CallbackInfo ci) {
		damascium$recent.forget();
	}
}
