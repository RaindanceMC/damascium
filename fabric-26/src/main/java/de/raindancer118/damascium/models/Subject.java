package de.raindancer118.damascium.models;

import net.minecraft.world.entity.Entity;

/** What Minecraft notes about an entity before it draws it. Expressions ask the entity itself, so the note has to know it. */
public interface Subject {
	/** @return null if there is none, or if no pack brings models */
	Entity damascium$entity();

	void damascium$setEntity(Entity entity);

	/** Whether it is drawn on a screen like the inventory. */
	boolean damascium$isOnScreen();

	void damascium$setOnScreen();
}
