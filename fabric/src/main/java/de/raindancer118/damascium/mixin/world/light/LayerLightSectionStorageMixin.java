package de.raindancer118.damascium.mixin.world.light;

import de.raindancer118.damascium.world.SectionBytes;
import it.unimi.dsi.fastutil.longs.Long2ByteMap;
import net.minecraft.world.level.lighting.LayerLightSectionStorage;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Mutable;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** Stores the states of sections in {@link SectionBytes}, which keeps neighbors next to each other in memory. */
@Mixin(LayerLightSectionStorage.class)
abstract class LayerLightSectionStorageMixin {
	@Shadow
	@Final
	@Mutable
	protected Long2ByteMap sectionStates;

	@Inject(method = "<init>", at = @At("RETURN"))
	private void damascium$useSectionBytes(CallbackInfo ci) {
		sectionStates = new SectionBytes();
	}
}
