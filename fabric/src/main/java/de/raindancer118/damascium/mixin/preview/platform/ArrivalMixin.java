package de.raindancer118.damascium.mixin.preview.platform;

import net.minecraft.client.multiplayer.ClientLevel;
import org.spongepowered.asm.mixin.Mixin;

/** Only NeoForge tells other mods about every new world. */
@Mixin(ClientLevel.class)
abstract class ArrivalMixin {
}
