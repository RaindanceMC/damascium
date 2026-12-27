package de.raindancer118.damascium.mixin.shading;

import com.llamalad7.mixinextras.injector.ModifyReturnValue;
import de.raindancer118.damascium.shading.Frame;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.world.level.CardinalLighting;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;

/** Packs darken the sides of blocks themselves. */
@Mixin(ClientLevel.class)
abstract class ClientLevelMixin {
	/** The same brightness on all sides. */
	@Unique
	private static final CardinalLighting damascium$BRIGHT = new CardinalLighting(1, 1, 1, 1, 1, 1);

	@ModifyReturnValue(method = "cardinalLighting", at = @At("RETURN"))
	private CardinalLighting damascium$bright(CardinalLighting own) {
		return Frame.shadesItself() ? damascium$BRIGHT : own;
	}
}
