package de.raindancer118.damascium.models;

import net.minecraft.client.model.geom.ModelPart;

/** All expressions of one model, as a class that {@link Weaver} makes. */
public abstract class Motion {
	/**
	 * Moves the parts for the entity that {@link EntityMoment} tells about.
	 *
	 * @param written what this wrote into Minecraft's parts the last time, for whichever entity, and behind all that what they had in the
	 * beginning. For each part one number per {@link Channel}
	 * @param memory of the entity
	 * @param shared what all entities remember together
	 * @param around the entity: shadow and leash, see {@link EntityOffsets}
	 * @param scratch for what several steps need, with anything in it
	 */
	public abstract void run(ModelPart[] parts, float[] written, double[] memory, double[] shared, double[] around, double[] scratch);

	/**
	 * What a part of Minecraft has before the pack moves it. Minecraft's animation does not touch everything. What it left alone still has
	 * the value for the entity before, and there this one goes on from its own.
	 *
	 * @param now what the part has
	 * @param written what the pack wrote there the last time
	 * @param remembered what the pack wrote there for this entity, or {@link Double#NaN}
	 * @param first what the part had in the beginning
	 */
	public static double beforeMoving(float now, float written, double remembered, float first) {
		if (now != written) {
			return now;
		}
		return Double.isNaN(remembered) ? first : remembered;
	}
}
