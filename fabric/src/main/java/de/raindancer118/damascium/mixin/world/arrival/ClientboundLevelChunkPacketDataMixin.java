package de.raindancer118.damascium.mixin.world.arrival;

import de.raindancer118.damascium.world.UnpackedChunk;
import net.minecraft.network.protocol.game.ClientboundLevelChunkPacketData;
import net.minecraft.world.level.chunk.LevelChunk;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;

/** Lets the {@link UnpackedChunk} travel with the data it was made of. */
@Mixin(ClientboundLevelChunkPacketData.class)
abstract class ClientboundLevelChunkPacketDataMixin implements UnpackedChunk.Holder {
	@Unique
	private LevelChunk damascium$unpackedChunk;

	@Override
	public LevelChunk damascium$takeUnpacked() {
		var chunk = damascium$unpackedChunk;
		damascium$unpackedChunk = null;
		return chunk;
	}

	@Override
	public void damascium$setUnpacked(LevelChunk chunk) {
		damascium$unpackedChunk = chunk;
	}
}
