package de.raindancer118.damascium.shaders;

/** Where a "texture.stage.sampler" of shaders.properties counts. The shadow belongs to GBUFFERS and final to COMPOSITE. */
public enum TextureStage {
	SETUP, BEGIN, SHADOWCOMP, PREPARE, GBUFFERS, DEFERRED, COMPOSITE;

	/** Or null. */
	static TextureStage of(String name) {
		for (var stage : values()) {
			if (stage.name().equalsIgnoreCase(name)) {
				return stage;
			}
		}
		return null;
	}
}
