package de.raindancer118.damascium.shading;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;

import de.raindancer118.damascium.engine.PipelineCopy;
import org.junit.jupiter.api.Test;

/** The glint is drawn from the same vertices as the thing that glitters. */
class GlintTest {
	@Test
	void itReadsTheSameVertices() {
		var glittering = PipelineCopy.all().filter(pipeline -> Glint.of(pipeline) != null).toList();
		assertFalse(glittering.isEmpty());
		for (var pipeline : glittering) {
			var of = pipeline.getVertexFormatBinding(0);
			var glint = Glint.of(pipeline).getVertexFormat();
			String name = pipeline.getLocation().toString();
			assertEquals(of.getVertexSize(), glint.getVertexSize(), name);
			assertEquals(of.getElement("Position").offset(), glint.getElement("Position").offset(), name);
			assertEquals(of.getElement(of.contains("UV3") ? "UV3" : "UV0").offset(), glint.getElement("UV0").offset(), name);
		}
	}

	@Test
	void otherThingsHaveNone() {
		var plain = PipelineCopy.all().filter(pipeline -> !pipeline.getShaderDefines().flags().contains("GLINT")).toList();
		assertFalse(plain.isEmpty());
		for (var pipeline : plain) {
			assertNull(Glint.of(pipeline), pipeline.getLocation().toString());
		}
	}
}
