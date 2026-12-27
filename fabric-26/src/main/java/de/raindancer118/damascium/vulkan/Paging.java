package de.raindancer118.damascium.vulkan;

import com.mojang.renderpearl.backend.vulkan.VulkanDevice;
import com.mojang.renderpearl.backend.vulkan.VulkanFeatureSets;
import com.mojang.renderpearl.backend.vulkan.init.FeatureSet;
import com.mojang.renderpearl.backend.vulkan.init.VulkanFeature;
import java.util.Set;

/** What a {@link PagedBuffer} needs. Vulkan wants to be asked for it when the game starts. */
public final class Paging {
	public static final FeatureSet FEATURES = new FeatureSet("Damascium: memory page by page", Set.of(),
			Set.of(new VulkanFeature(VulkanFeatureSets.VK10_FEATURES_STRUCT, "sparseBinding"),
					new VulkanFeature(VulkanFeatureSets.VK10_FEATURES_STRUCT, "sparseResidencyBuffer")));

	private Paging() {}

	static boolean isOn(VulkanDevice device) {
		return device.enabledFeatures.contains(FEATURES);
	}
}
