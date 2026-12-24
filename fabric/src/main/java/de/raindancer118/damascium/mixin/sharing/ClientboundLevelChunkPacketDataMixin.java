package de.raindancer118.damascium.mixin.sharing;

import com.llamalad7.mixinextras.injector.ModifyExpressionValue;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import de.raindancer118.damascium.sharing.ChunkParcel;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.protocol.game.ClientboundLevelChunkPacketData;
import net.minecraft.world.level.chunk.LevelChunk;
import org.objectweb.asm.Opcodes;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;

/**
 * Lets the packet with a chunk keep a {@link ChunkParcel} instead of the finished bytes, which it writes when somebody asks for them.
 */
@Mixin(ClientboundLevelChunkPacketData.class)
abstract class ClientboundLevelChunkPacketDataMixin {
	@Unique
	private ChunkParcel damascium$parcel;

	@WrapOperation(
			method = "<init>(Lnet/minecraft/world/level/chunk/LevelChunk;)V",
			at = @At(
					value = "INVOKE",
					target = "Lnet/minecraft/network/protocol/game/ClientboundLevelChunkPacketData;calculateChunkSize(Lnet/minecraft/world/level/chunk/LevelChunk;)I"))
	private int damascium$pack(LevelChunk chunk, Operation<Integer> original) {
		damascium$parcel = ChunkParcel.of(chunk);
		return damascium$parcel == null ? original.call(chunk) : 0;
	}

	@WrapOperation(
			method = "<init>(Lnet/minecraft/world/level/chunk/LevelChunk;)V",
			at = @At(
					value = "INVOKE",
					target = "Lnet/minecraft/network/protocol/game/ClientboundLevelChunkPacketData;extractChunkData(Lnet/minecraft/network/FriendlyByteBuf;Lnet/minecraft/world/level/chunk/LevelChunk;)V"))
	private void damascium$skipExtraction(FriendlyByteBuf buffer, LevelChunk chunk, Operation<Void> original) {
		if (damascium$parcel == null) {
			original.call(buffer, chunk);
		}
	}

	@WrapOperation(
			method = "write",
			at = @At(
					value = "INVOKE",
					target = "Lnet/minecraft/network/RegistryFriendlyByteBuf;writeVarInt(I)Lnet/minecraft/network/FriendlyByteBuf;"))
	private FriendlyByteBuf damascium$writeSize(RegistryFriendlyByteBuf out, int size, Operation<FriendlyByteBuf> original) {
		return original.call(out, damascium$parcel == null ? size : damascium$parcel.size());
	}

	@WrapOperation(
			method = "write",
			at = @At(
					value = "INVOKE",
					target = "Lnet/minecraft/network/RegistryFriendlyByteBuf;writeBytes([B)Lnet/minecraft/network/FriendlyByteBuf;"))
	private FriendlyByteBuf damascium$write(RegistryFriendlyByteBuf out, byte[] bytes, Operation<FriendlyByteBuf> original) {
		if (damascium$parcel == null) {
			return original.call(out, bytes);
		}
		damascium$parcel.write(out);
		return out;
	}

	@ModifyExpressionValue(
			method = "getReadBuffer",
			at = @At(
					value = "FIELD",
					opcode = Opcodes.GETFIELD,
					target = "Lnet/minecraft/network/protocol/game/ClientboundLevelChunkPacketData;buffer:[B"))
	private byte[] damascium$bytes(byte[] bytes) {
		return damascium$parcel == null ? bytes : damascium$parcel.toBytes();
	}
}
