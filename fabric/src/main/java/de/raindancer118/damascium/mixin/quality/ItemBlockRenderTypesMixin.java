package de.raindancer118.damascium.mixin.quality;

import de.raindancer118.damascium.Settings;
import net.minecraft.client.renderer.ItemBlockRenderTypes;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.ModifyVariable;

/** Leaves can be see-through or solid, no matter what the other graphics are set to. */
@Mixin(ItemBlockRenderTypes.class)
abstract class ItemBlockRenderTypesMixin {
	/** Only leaves ask for it. */
	@ModifyVariable(method = "setFancy", at = @At("HEAD"), argsOnly = true)
	private static boolean damascium$leaves(boolean isFancy) {
		int wish = Settings.get().leaves;
		return wish == 0 ? isFancy : wish == 2;
	}
}
