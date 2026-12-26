package de.raindancer118.damascium.shading;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import de.raindancer118.damascium.shaders.Directives;
import org.junit.jupiter.api.Test;

class SamplerUnitsTest {
	private final Directives directives = new Directives();

	private boolean hasOneSize(int unit) {
		return SamplerUnits.hasOneSize(unit, directives, false);
	}

	@Test
	void theLightHasOneSize() {
		assertTrue(hasOneSize(TextureUnits.LIGHT));
		assertFalse(hasOneSize(TextureUnits.ALBEDO));
		assertFalse(hasOneSize(TextureUnits.COLORS + 5));
	}

	@Test
	void theShadowHasOneSizeUnlessThePackWantsMore() {
		directives.shadowColors[1].mipmap = true;
		directives.shadowDepths[0].mipmap = true;
		assertTrue(hasOneSize(TextureUnits.SHADOW_COLORS));
		assertFalse(hasOneSize(TextureUnits.SHADOW_COLORS + 1));
		assertFalse(hasOneSize(TextureUnits.SHADOW_DEPTHS));
		assertTrue(hasOneSize(TextureUnits.SHADOW_DEPTHS + 1));
		assertFalse(hasOneSize(TextureUnits.SHADOW_COMPARED));
		assertTrue(hasOneSize(TextureUnits.SHADOW_COMPARED + 1));
	}

	@Test
	void mapsOfTheSurfaceOnlyHaveOneWithoutATexture() {
		assertFalse(hasOneSize(TextureUnits.NORMALS));
		assertTrue(SamplerUnits.hasOneSize(TextureUnits.NORMALS, directives, true));
	}
}
