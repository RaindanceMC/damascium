package de.raindancer118.damascium.mixin.sharing.light;

import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import de.raindancer118.damascium.sharing.SharedLight;
import net.minecraft.world.level.chunk.DataLayer;
import net.minecraft.world.level.chunk.storage.ChunkSerializer;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

/** Saves and loads light without copying its bytes, see {@link SharedLight}. */
@Mixin(ChunkSerializer.class)
abstract class ChunkSerializerMixin {
	@WrapOperation(method = "write", at = @At(value = "INVOKE", target = "Lnet/minecraft/world/level/chunk/DataLayer;getData()[B"))
	private static byte[] damascium$onlyRead(DataLayer layer, Operation<byte[]> original) {
		return SharedLight.read(layer);
	}

	@WrapOperation(method = "read", at = @At(value = "NEW", target = "([B)Lnet/minecraft/world/level/chunk/DataLayer;"))
	private static DataLayer damascium$share(byte[] bytes, Operation<DataLayer> original) {
		return SharedLight.createLayer(bytes);
	}
}
