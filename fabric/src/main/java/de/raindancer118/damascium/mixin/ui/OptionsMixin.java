package de.raindancer118.damascium.mixin.ui;

import de.raindancer118.damascium.ui.Keys;
import net.minecraft.client.KeyMapping;
import net.minecraft.client.Options;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Mutable;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** Adds our keys to those in {@link Options}, so that players find and change them where all others are. */
@Mixin(Options.class)
abstract class OptionsMixin {
	@Shadow
	@Final
	@Mutable
	public KeyMapping[] keyMappings;

	/** Before the file is read, which says where the player put them. */
	@Inject(method = "load()V", at = @At("HEAD"))
	private void damascium$addKeys(CallbackInfo ci) {
		keyMappings = Keys.addTo(keyMappings);
	}
}
