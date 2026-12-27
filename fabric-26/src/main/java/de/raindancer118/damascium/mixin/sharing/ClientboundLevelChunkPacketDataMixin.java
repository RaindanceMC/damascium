package de.raindancer118.damascium.mixin.sharing;

import com.llamalad7.mixinextras.injector.ModifyExpressionValue;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import de.raindancer118.damascium.sharing.ChunkParcel;
import java.util.function.Function;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.network.protocol.game.ClientboundLevelChunkPacketData;
import net.minecraft.world.level.chunk.LevelChunk;
import org.objectweb.asm.Opcodes;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.ModifyArg;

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

	/** The packet is written from another thread than the one that made it. */
	@ModifyArg(
			method = "<clinit>",
			index = 3,
			at = @At(
					value = "INVOKE",
					target = "Lnet/minecraft/network/codec/StreamCodec;composite(Lnet/minecraft/network/codec/StreamCodec;Ljava/util/function/Function;Lnet/minecraft/network/codec/StreamCodec;Ljava/util/function/Function;Lnet/minecraft/network/codec/StreamCodec;Ljava/util/function/Function;Lcom/mojang/datafixers/util/Function3;)Lnet/minecraft/network/codec/StreamCodec;"))
	private static Function<ClientboundLevelChunkPacketData, byte[]> damascium$write(
			Function<ClientboundLevelChunkPacketData, byte[]> original) {
		return packet -> {
			var parcel = ((ClientboundLevelChunkPacketDataMixin) (Object) packet).damascium$parcel;
			return parcel == null ? original.apply(packet) : parcel.toBytes();
		};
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
