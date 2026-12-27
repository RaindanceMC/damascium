package de.raindancer118.damascium.mixin.card;

import com.mojang.renderpearl.backend.vulkan.VulkanBackend;
import org.lwjgl.util.vma.VmaAllocatorCreateInfo;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.ModifyArg;

/**
 * Minecraft takes memory from Vulkan in blocks of up to 256 MB and leaves much of the last one empty, on the graphics card as well as next
 * to it. Ours are small, and whatever needs more than half of one gets its own as before.
 */
@Mixin(VulkanBackend.class)
abstract class AllocatorMixin {
	private static final long DAMASCIUM$BLOCK = 16 << 20;

	@ModifyArg(
			method = "createVma",
			at = @At(
					value = "INVOKE",
					target = "Lorg/lwjgl/util/vma/Vma;vmaCreateAllocator(Lorg/lwjgl/util/vma/VmaAllocatorCreateInfo;Lorg/lwjgl/PointerBuffer;)I"),
			index = 0)
	private static VmaAllocatorCreateInfo damascium$smallBlocks(VmaAllocatorCreateInfo wanted) {
		return wanted.preferredLargeHeapBlockSize(DAMASCIUM$BLOCK);
	}
}
