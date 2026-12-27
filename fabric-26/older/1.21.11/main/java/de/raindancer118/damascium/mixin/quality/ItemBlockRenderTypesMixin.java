package de.raindancer118.damascium.mixin.quality;

import com.llamalad7.mixinextras.injector.ModifyReturnValue;
import de.raindancer118.damascium.looks.BlockLooks;
import net.minecraft.client.renderer.ItemBlockRenderTypes;
import net.minecraft.client.renderer.chunk.ChunkSectionLayer;
import net.minecraft.world.level.block.state.BlockState;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

/** Wool with hair has holes. */
@Mixin(ItemBlockRenderTypes.class)
abstract class ItemBlockRenderTypesMixin {
	@ModifyReturnValue(method = "getChunkRenderType", at = @At("RETURN"))
	private static ChunkSectionLayer damascium$hair(ChunkSectionLayer layer, BlockState state) {
		return BlockLooks.hasHair(state) ? ChunkSectionLayer.CUTOUT : layer;
	}
}
