package de.raindancer118.damascium.shaders;

import java.util.Locale;

/** What a pack may ask for with "iris.features.required" and "iris.features.optional". */
public enum Feature {
	SEPARATE_HARDWARE_SAMPLERS, HIGHER_SHADOWCOLOR, CUSTOM_IMAGES, PER_BUFFER_BLENDING, COMPUTE_SHADERS, TESSELLATION_SHADERS,
	ENTITY_TRANSLUCENT, REVERSED_CULLING, BLOCK_EMISSION_ATTRIBUTE, CAN_DISABLE_WEATHER, SSBO;

	/** Or null. */
	static Feature of(String name) {
		String upper = name.toUpperCase(Locale.ROOT);
		if (upper.equals("TESSELATION_SHADERS")) {
			return TESSELLATION_SHADERS;
		}
		for (var feature : values()) {
			if (feature.name().equals(upper)) {
				return feature;
			}
		}
		return null;
	}
}
