package de.raindancer118.damascium.mixin;

import com.mojang.blaze3d.vulkan.VulkanBackend;
import com.mojang.blaze3d.vulkan.VulkanPhysicalDevice;
import com.mojang.blaze3d.vulkan.init.VulkanFeature;
import com.mojang.blaze3d.vulkan.init.VulkanPNextStruct;
import de.raindancer118.damascium.vulkan.Paging;
import java.util.Collection;
import java.util.Set;
import org.lwjgl.vulkan.VkDevice;
import org.lwjgl.vulkan.VkPhysicalDevice;
import org.lwjgl.vulkan.VkPhysicalDeviceFeatures;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/**
 * Our draws from a buffer start with any section. Vulkan wants to be asked for that, and Minecraft only does since 26.3. The same goes for
 * what {@link Paging} is about.
 */
@Mixin(VulkanBackend.class)
abstract class VulkanBackendMixin {
	@Shadow
	@Final
	public static VulkanPNextStruct VK10_FEATURES_STRUCT;

	@Shadow
	private static boolean isFeatureSupported(VkPhysicalDevice card, VulkanFeature feature) {
		throw new AssertionError();
	}

	@Inject(
			method = "createDevice(Ljava/util/Collection;Lcom/mojang/blaze3d/vulkan/VulkanPhysicalDevice;Ljava/util/Set;)Lorg/lwjgl/vulkan/VkDevice;",
			at = @At("HEAD"))
	private static void damascium$askForMore(Collection<String> extensions, VulkanPhysicalDevice card, Set<VulkanFeature> features,
			CallbackInfoReturnable<VkDevice> result) {
		var anywhere = new VulkanFeature(VK10_FEATURES_STRUCT, "drawIndirectFirstInstance",
				VkPhysicalDeviceFeatures.DRAWINDIRECTFIRSTINSTANCE);
		if (isFeatureSupported(card.vkPhysicalDevice(), anywhere)) {
			features.add(anywhere);
		}
		var binding = new VulkanFeature(VK10_FEATURES_STRUCT, "sparseBinding", VkPhysicalDeviceFeatures.SPARSEBINDING);
		var residency = new VulkanFeature(VK10_FEATURES_STRUCT, "sparseResidencyBuffer", VkPhysicalDeviceFeatures.SPARSERESIDENCYBUFFER);
		if (isFeatureSupported(card.vkPhysicalDevice(), binding) && isFeatureSupported(card.vkPhysicalDevice(), residency)) {
			features.add(binding);
			features.add(residency);
			Paging.on();
		}
	}
}
