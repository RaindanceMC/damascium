package de.raindancer118.damascium.mixin.world.arrival;

import de.raindancer118.damascium.world.UnpackedChunk;
import net.minecraft.network.protocol.game.ClientboundLevelChunkPacketData;
import net.minecraft.world.level.chunk.LevelChunk;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;

@Mixin(ClientboundLevelChunkPacketData.class)
abstract class ClientboundLevelChunkPacketDataMixin implements UnpackedChunk.Holder {
	@Unique
	private LevelChunk damascium$arrival;

	@Override
	public LevelChunk damascium$takeArrival() {
		var chunk = damascium$arrival;
		damascium$arrival = null;
		return chunk;
	}

	@Override
	public void damascium$arrived(LevelChunk chunk) {
		damascium$arrival = chunk;
	}
}
