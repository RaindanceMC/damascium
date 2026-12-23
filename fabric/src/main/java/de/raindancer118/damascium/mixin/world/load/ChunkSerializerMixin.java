package de.raindancer118.damascium.mixin.world.load;

import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import com.mojang.serialization.Codec;
import com.mojang.serialization.DataResult;
import com.mojang.serialization.DynamicOps;
import de.raindancer118.damascium.world.Sooner;
import net.minecraft.world.level.chunk.storage.ChunkSerializer;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

@Mixin(ChunkSerializer.class)
abstract class ChunkSerializerMixin {
	@WrapOperation(method = "read", at = @At(value = "INVOKE", remap = false,
		target = "Lcom/mojang/serialization/Codec;parse(Lcom/mojang/serialization/DynamicOps;Ljava/lang/Object;)Lcom/mojang/serialization/DataResult;"))
	private static DataResult<?> damascium$takePrepared(Codec<?> codec, DynamicOps<?> tags, Object tag, Operation<DataResult<?>> parse) {
		var prepared = Sooner.take(tag);
		return prepared == null ? parse.call(codec, tags, tag) : prepared;
	}
}
