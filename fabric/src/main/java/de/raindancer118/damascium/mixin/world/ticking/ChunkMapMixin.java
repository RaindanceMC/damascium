package de.raindancer118.damascium.mixin.world.ticking;

import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import de.raindancer118.damascium.world.TickingChunks;
import it.unimi.dsi.fastutil.longs.Long2ObjectLinkedOpenHashMap;
import net.minecraft.server.level.ChunkHolder;
import net.minecraft.server.level.ChunkMap;
import net.minecraft.server.level.ServerChunkCache;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;

/** Numbers all chunks in the order in which they are put into the map, which is also the order of {@link TickingChunks}. */
@Mixin(ChunkMap.class)
abstract class ChunkMapMixin implements TickingChunks.Keeper<ChunkHolder, ServerChunkCache.ChunkAndHolder> {
	@Unique
	private final TickingChunks<ChunkHolder, ServerChunkCache.ChunkAndHolder> damascium$tickingChunks = new TickingChunks<>(holder -> {
		var chunk = holder.getTickingChunk();
		return chunk == null ? null : ChunkAndHolderAccessor.damascium$pair(chunk, holder);
	});
	@Unique
	private long damascium$nextNumber;

	@Override
	public TickingChunks<ChunkHolder, ServerChunkCache.ChunkAndHolder> damascium$tickingChunks() {
		return damascium$tickingChunks;
	}

	@WrapOperation(
			method = "updateChunkScheduling",
			at = @At(
					value = "INVOKE",
					target = "Lit/unimi/dsi/fastutil/longs/Long2ObjectLinkedOpenHashMap;put(JLjava/lang/Object;)Ljava/lang/Object;"))
	private Object damascium$number(Long2ObjectLinkedOpenHashMap<ChunkHolder> chunks, long key, Object holder, Operation<Object> put) {
		((TickingChunks.Member) holder).damascium$setNumber(damascium$nextNumber++);
		return put.call(chunks, key, holder);
	}
}
