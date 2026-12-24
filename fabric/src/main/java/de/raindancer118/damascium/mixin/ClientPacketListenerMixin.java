package de.raindancer118.damascium.mixin;

import com.llamalad7.mixinextras.injector.v2.WrapWithCondition;
import de.raindancer118.damascium.engine.ChunkArrival;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.multiplayer.ClientPacketListener;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

@Mixin(ClientPacketListener.class)
abstract class ClientPacketListenerMixin {
	@WrapWithCondition(
			method = "enableChunkLight",
			at = @At(value = "INVOKE", target = "Lnet/minecraft/client/multiplayer/ClientLevel;setSectionDirtyWithNeighbors(III)V"))
	private boolean damascium$tell(ClientLevel level, int x, int y, int z) {
		return ChunkArrival.isEnough(level.getSectionIndexFromSectionY(y), level.getSectionsCount());
	}
}
