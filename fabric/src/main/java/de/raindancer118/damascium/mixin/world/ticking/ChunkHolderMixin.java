package de.raindancer118.damascium.mixin.world.ticking;

import de.raindancer118.damascium.world.TickingChunks;
import de.raindancer118.damascium.world.TickingRules;
import java.util.BitSet;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.Executor;
import net.minecraft.server.level.ChunkHolder;
import net.minecraft.server.level.ChunkMap;
import net.minecraft.server.level.ChunkResult;
import net.minecraft.server.level.ServerChunkCache;
import net.minecraft.world.level.chunk.LevelChunk;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** Adds a chunk to {@link TickingChunks} as long as it ticks, and marks it there when it has changes for the players. */
@Mixin(ChunkHolder.class)
abstract class ChunkHolderMixin implements TickingChunks.Member {
	@Shadow
	@Final
	private static CompletableFuture<ChunkResult<LevelChunk>> UNLOADED_LEVEL_CHUNK_FUTURE;
	@Shadow
	private volatile CompletableFuture<ChunkResult<LevelChunk>> tickingChunkFuture;
	@Shadow
	private boolean hasChangedSections;
	@Shadow
	@Final
	private BitSet blockChangedLightSectionFilter;
	@Shadow
	@Final
	private BitSet skyChangedLightSectionFilter;
	@Shadow
	@Final
	private ChunkHolder.PlayerProvider playerProvider;
	@Unique
	private long damascium$number;
	@Unique
	private boolean damascium$isListed;
	@Unique
	private boolean damascium$isMarkedChanged;

	@Override
	public void damascium$setNumber(long number) {
		damascium$number = number;
	}

	@Override
	public void damascium$clearChanged() {
		damascium$isMarkedChanged = false;
	}

	@Inject(method = {"blockChanged", "sectionLightChanged"}, at = @At("RETURN"))
	private void damascium$tell(CallbackInfo ci) {
		if (damascium$isListed && !damascium$isMarkedChanged && TickingRules.ARE_CHANGES_RELIABLE
				&& (hasChangedSections || !skyChangedLightSectionFilter.isEmpty() || !blockChangedLightSectionFilter.isEmpty())) {
			damascium$isMarkedChanged = true;
			((TickingChunks.Keeper<?, ?>) playerProvider).damascium$tickingChunks().markChanged(damascium$number);
		}
	}

	/** No other method decides whether the chunk ticks. */
	@Inject(method = "updateFutures", at = @At("RETURN"))
	@SuppressWarnings("unchecked")
	private void damascium$comeOrGo(ChunkMap chunks, Executor mainThread, CallbackInfo ci) {
		boolean ticks = tickingChunkFuture != UNLOADED_LEVEL_CHUNK_FUTURE;
		if (ticks == damascium$isListed || !TickingRules.IS_LIST_RELIABLE) {
			return;
		}
		damascium$isListed = ticks;
		var tickingChunks = ((TickingChunks.Keeper<ChunkHolder, ServerChunkCache.ChunkAndHolder>) chunks).damascium$tickingChunks();
		if (ticks) {
			var self = (ChunkHolder) (Object) this;
			tickingChunks.add(damascium$number, self.getPos().x, self.getPos().z, self);
			damascium$tell(ci);
		} else {
			tickingChunks.remove(damascium$number);
			damascium$isMarkedChanged = false;
		}
	}
}
