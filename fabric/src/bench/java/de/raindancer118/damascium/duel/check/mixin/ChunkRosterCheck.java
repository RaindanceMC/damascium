package de.raindancer118.damascium.duel.check.mixin;

import com.llamalad7.mixinextras.sugar.Local;
import de.raindancer118.damascium.duel.check.Checks;
import de.raindancer118.damascium.mixin.world.ticking.ChunkAndHolderAccessor;
import java.util.ArrayList;
import java.util.List;
import net.minecraft.server.level.ChunkMap;
import net.minecraft.server.level.ServerChunkCache;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** The list of all chunks that tick. */
@Mixin(ServerChunkCache.class)
abstract class ChunkRosterCheck {
	@Shadow
	@Final
	public ChunkMap chunkMap;

	@Inject(
			method = "tickChunks",
			at = @At(value = "INVOKE", target = "Lnet/minecraft/server/level/DistanceManager;getNaturalSpawnChunkCount()I"))
	private void duel$walkThroughAll(CallbackInfo ci, @Local List<ServerChunkCache.ChunkAndHolder> called) {
		var all = new ArrayList<ServerChunkCache.ChunkAndHolder>();
		for (var holder : chunkMap.getChunks()) {
			var chunk = holder.getTickingChunk();
			if (chunk != null) {
				all.add(ChunkAndHolderAccessor.damascium$pair(chunk, holder));
			}
		}
		Checks.same("ticking chunks", all.equals(called), () -> all.size() + " instead of " + called.size());
	}
}
