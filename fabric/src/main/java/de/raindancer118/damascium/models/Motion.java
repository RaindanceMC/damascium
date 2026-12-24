package de.raindancer118.damascium.models;

import net.minecraft.client.model.geom.ModelPart;

/** All expressions of one model, as a class that {@link Weaver} makes. */
public abstract class Motion {
	/**
	 * Moves the parts for the entity that {@link EntityMoment} tells about.
	 *
	 * @param left what this wrote into Minecraft's parts the last time, for whichever entity, and behind all that what they had in the
	 * beginning
	 * @param memory of the entity
	 * @param shared what all entities remember together
	 * @param around the entity: shadow and leash, see {@link EntityOffsets}
	 * @param room for what several steps need, with anything in it
	 */
	public abstract void run(ModelPart[] parts, float[] left, double[] memory, double[] shared, double[] around, double[] room);

	/**
	 * What a part of Minecraft has before the pack moves it. Minecraft's animation does not touch everything. What it left alone still has
	 * the value
	 * for the entity before, and there this one goes on from its own.
	 */
	public static double since(float now, float left, double remembered, float first) {
		return now != left ? now : remembered == remembered ? remembered : first;
	}
}
