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
	private boolean damascium$isCalled;
	@Unique
	private boolean damascium$isNew;

	@Override
	public void damascium$number(long number) {
		damascium$number = number;
	}

	@Override
	public void damascium$isOld() {
		damascium$isNew = false;
	}

	@Inject(method = {"blockChanged", "sectionLightChanged"}, at = @At("RETURN"))
	private void damascium$tell(CallbackInfo ci) {
		if (damascium$isCalled && !damascium$isNew && TickingRules.ARE_NEWS_KNOWN
				&& (hasChangedSections || !skyChangedLightSectionFilter.isEmpty() || !blockChangedLightSectionFilter.isEmpty())) {
			damascium$isNew = true;
			((TickingChunks.Keeper<?, ?>) playerProvider).damascium$roster().tell(damascium$number);
		}
	}

	/** Nobody else gives a chunk another future. */
	@Inject(method = "updateFutures", at = @At("RETURN"))
	@SuppressWarnings("unchecked")
	private void damascium$comeOrGo(ChunkMap chunks, Executor main, CallbackInfo ci) {
		boolean ticks = tickingChunkFuture != UNLOADED_LEVEL_CHUNK_FUTURE;
		if (ticks == damascium$isCalled || !TickingRules.IS_KNOWN) {
			return;
		}
		damascium$isCalled = ticks;
		var roster = ((TickingChunks.Keeper<ChunkHolder, ServerChunkCache.ChunkAndHolder>) chunks).damascium$roster();
		if (ticks) {
			var self = (ChunkHolder) (Object) this;
			roster.enter(damascium$number, self.getPos().x, self.getPos().z, self);
			damascium$tell(ci);
		} else {
			roster.leave(damascium$number);
			damascium$isNew = false;
		}
	}
}
