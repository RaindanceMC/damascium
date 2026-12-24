package de.raindancer118.damascium.mixin.preview.platform;

import com.llamalad7.mixinextras.injector.v2.WrapWithCondition;
import de.raindancer118.damascium.preview.SceneLevel;
import net.minecraft.client.multiplayer.ClientLevel;
import net.neoforged.bus.api.Event;
import net.neoforged.bus.api.IEventBus;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

/** Other mods would take the preview for a world the player is in now. */
@Mixin(ClientLevel.class)
abstract class ArrivalMixin {
	@WrapWithCondition(
			method = "<init>",
			at = @At(
					value = "INVOKE",
					target = "Lnet/neoforged/bus/api/IEventBus;post(Lnet/neoforged/bus/api/Event;)Lnet/neoforged/bus/api/Event;"))
	private boolean damascium$isReal(IEventBus bus, Event event) {
		return !((Object) this instanceof SceneLevel);
	}
}
