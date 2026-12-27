package de.raindancer118.damascium.mixin.quality;

import com.llamalad7.mixinextras.injector.ModifyReturnValue;
import de.raindancer118.damascium.Settings;
import net.minecraft.client.renderer.block.model.properties.conditional.IsXmas;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

/** The same as {@link ChestRendererMixin} for chests that are no blocks, like those in minecarts. */
@Mixin(IsXmas.class)
abstract class IsXmasMixin {
	@ModifyReturnValue(method = "get", at = @At("RETURN"))
	private boolean damascium$presents(boolean isChristmas) {
		int wish = Settings.get().christmasChests;
		return wish == 0 ? isChristmas : wish == 1;
	}
}
