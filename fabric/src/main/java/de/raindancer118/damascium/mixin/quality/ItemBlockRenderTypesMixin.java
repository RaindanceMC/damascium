package de.raindancer118.damascium.mixin.quality;

import com.llamalad7.mixinextras.injector.ModifyReturnValue;
import de.raindancer118.damascium.Settings;
import de.raindancer118.damascium.looks.BlockLooks;
import net.minecraft.client.renderer.ItemBlockRenderTypes;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.world.level.block.state.BlockState;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.ModifyVariable;

/** Leaves can be see-through or solid, no matter what the other graphics are set to. Wool with hair has holes. */
@Mixin(ItemBlockRenderTypes.class)
abstract class ItemBlockRenderTypesMixin {
	/** Only leaves ask for it. */
	@ModifyVariable(method = "setFancy", at = @At("HEAD"), argsOnly = true)
	private static boolean damascium$leaves(boolean isFancy) {
		var settings = Settings.get();
		return BlockLooks.needsHoles(settings) || (settings.leaves == 0 ? isFancy : settings.leaves == 2);
	}

	/** NeoForge asks the model instead, see Additions. */
	@ModifyReturnValue(method = "getChunkRenderType", at = @At("RETURN"))
	private static RenderType damascium$hair(RenderType layer, BlockState state) {
		return BlockLooks.hasHair(state) ? RenderType.cutoutMipped() : layer;
	}
}
