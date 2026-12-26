package de.raindancer118.damascium.shading;

import static org.junit.jupiter.api.Assertions.assertEquals;

import de.raindancer118.damascium.shaders.ProgramId;
import de.raindancer118.damascium.shaders.RenderStage;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

class SubstitutesTest {
	/** A name is drawn twice, once through walls and once where nothing is in front of it. */
	@ParameterizedTest
	@ValueSource(strings = {"rendertype_text", "rendertype_text_intensity", "rendertype_text_background"})
	void packsCanTellNamesFromCreatures(String shader) {
		assertEquals(ProgramId.TEXT, Substitutes.of(shader, RenderStage.ENTITIES, false).program());
		assertEquals(ProgramId.TEXT_SEE_THROUGH, Substitutes.of(shader + "_see_through", RenderStage.ENTITIES, false).program());
	}

	@ParameterizedTest
	@ValueSource(strings = {"rendertype_text", "rendertype_text_intensity"})
	void lettersOnSignsBelongToTheBlock(String shader) {
		assertEquals(ProgramId.BLOCK_TRANSLUCENT, Substitutes.of(shader, RenderStage.BLOCK_ENTITIES, false).program());
	}
}
