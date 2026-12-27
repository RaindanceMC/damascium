package de.raindancer118.damascium.shading;

import net.minecraft.world.item.ItemStack;

/** The look of an item, which remembers whose it is. */
public interface ItemOwner {
	void damascium$item(ItemStack item);
}
