package de.raindancer118.damascium.mixin.shading;

import de.raindancer118.damascium.shading.PackIds;
import java.util.Map;
import net.minecraft.core.MappedRegistry;
import net.minecraft.core.registries.BuiltInRegistries;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** Tells the shader pack that blocks have other tags now, its numbers for blocks may follow from them. */
@Mixin(MappedRegistry.class)
abstract class MappedRegistryMixin {
	@Inject(method = "bindTags", at = @At("RETURN"))
	private void damascium$bound(Map<?, ?> tags, CallbackInfo ci) {
		if ((Object) this == BuiltInRegistries.BLOCK) {
			PackIds.tagsChanged();
		}
	}
}
