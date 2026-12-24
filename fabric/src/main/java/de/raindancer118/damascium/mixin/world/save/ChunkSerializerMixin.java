package de.raindancer118.damascium.mixin.world.save;

import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import com.mojang.serialization.Codec;
import com.mojang.serialization.DataResult;
import com.mojang.serialization.DynamicOps;
import de.raindancer118.damascium.world.LazyTag;
import net.minecraft.nbt.Tag;
import net.minecraft.world.level.chunk.PalettedContainer;
import net.minecraft.world.level.chunk.storage.ChunkSerializer;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

/**
 * Packs the blocks and biomes of a saved chunk on the thread that writes the file, see {@link LazyTag}. The server thread only copies them.
 */
@Mixin(ChunkSerializer.class)
abstract class ChunkSerializerMixin {
	@WrapOperation(
			method = "write",
			at = @At(
					value = "INVOKE",
					remap = false,
					target = "Lcom/mojang/serialization/Codec;encodeStart(Lcom/mojang/serialization/DynamicOps;Ljava/lang/Object;)Lcom/mojang/serialization/DataResult;"))
	private static DataResult<Tag> damascium$packLater(Codec<?> codec, DynamicOps<Tag> tags, Object value,
			Operation<DataResult<Tag>> encode) {
		return value instanceof PalettedContainer<?> container
				? DataResult.success(LazyTag.pack(container, copy -> encode.call(codec, tags, copy).getOrThrow()))
				: encode.call(codec, tags, value);
	}
}
