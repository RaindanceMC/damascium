package de.raindancer118.damascium.mixin;

import com.llamalad7.mixinextras.injector.ModifyReturnValue;
import com.mojang.renderpearl.backend.vulkan.VulkanFeatureSets;
import com.mojang.renderpearl.backend.vulkan.init.FeatureSet;
import de.raindancer118.damascium.vulkan.Paging;
import java.util.HashSet;
import java.util.Set;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

/** Turns on what {@link Paging} needs, on cards that have it. */
@Mixin(VulkanFeatureSets.class)
abstract class VulkanFeatureSetsMixin {
	@ModifyReturnValue(method = "optionalFeatureSets", at = @At("RETURN"))
	private static Set<FeatureSet> damascium$paging(Set<FeatureSet> sets) {
		var more = new HashSet<>(sets);
		more.add(Paging.FEATURES);
		return more;
	}
}
