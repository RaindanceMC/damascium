package de.raindancer118.damascium.models;

import java.util.List;

/**
 * Where the finished class of a model finds its parts, and entities their variables.
 *
 * @param model its name, which tells apart what the parts of different models remember
 * @param bones in the order of the parts that {@link Motion#run} gets
 */
record Wiring(String model, List<Bone> bones, Slots memory, Slots shared) {
	/** The name that a value of a part is remembered under. */
	static String name(String model, Place place) {
		return model + "#" + place.bone() + "#" + place.channel();
	}

	/** @return where the entity remembers this value of a part */
	int remembered(Place place) {
		return memory.get(name(model, place));
	}

	/** @return where Motion notes what it wrote into this value of a part */
	int written(Place place) {
		return bones.indexOf(place.bone()) * Channel.COUNT + place.channel().ordinal();
	}

	/** @return where Motion finds what this value of a part was in the beginning */
	int first(Place place) {
		return written(place) + bones.size() * Channel.COUNT;
	}
}
