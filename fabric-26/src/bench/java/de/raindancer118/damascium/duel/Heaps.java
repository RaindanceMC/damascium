package de.raindancer118.damascium.duel;

import java.util.StringJoiner;
import org.lwjgl.system.MemoryStack;
import org.lwjgl.util.vma.Vma;
import org.lwjgl.util.vma.VmaBudget;
import org.lwjgl.vulkan.VK12;

/** The memory Minecraft has from Vulkan. It comes in blocks, and not all of a block is in use. */
public final class Heaps {
	private static final double MEGABYTE = 1 << 20;

	private Heaps() {}

	/** @param vma what gives out the memory */
	public static String tell(long vma) {
		var all = new StringJoiner(", ");
		try (var stack = MemoryStack.stackPush()) {
			var heaps = VmaBudget.calloc(VK12.VK_MAX_MEMORY_HEAPS, stack);
			Vma.vmaGetHeapBudgets(vma, heaps);
			for (int i = 0; i < heaps.capacity(); i++) {
				var given = heaps.get(i).statistics();
				if (given.blockBytes() > 0) {
					all.add(String.format("heap %d has %.1f MB in %d blocks and %.1f MB of it in use", i, given.blockBytes() / MEGABYTE,
							given.blockCount(), given.allocationBytes() / MEGABYTE));
				}
			}
		}
		return all.toString();
	}
}
