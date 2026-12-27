package de.raindancer118.damascium.vulkan;

import com.mojang.blaze3d.vulkan.VulkanDevice;

/** What a {@link PagedBuffer} needs. Minecraft does not remember what it asked Vulkan for, so whoever adds it says so. */
public final class Paging {
	private static boolean isOn;

	private Paging() {}

	/** The graphics card has it, and the game asked for it. */
	public static void on() {
		isOn = true;
	}

	static boolean isOn(VulkanDevice device) {
		return isOn;
	}
}
