package de.raindancer118.damascium.shaders;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.List;
import java.util.stream.Stream;
import org.junit.jupiter.api.Test;

class PicturesTest {
	private static Program drawing(String buffers) {
		var warnings = new Warnings();
		var sources = new Preprocessor.Result[Stage.values().length];
		var fragment = Unit.glsl(SourceFile.of("a.fsh", "/* DRAWBUFFERS:" + buffers + " */\nvoid main() { gl_FragData[0] = vec4(1); }"),
				warnings);
		sources[Stage.FRAGMENT.ordinal()] = Preprocessor.glsl(fragment, null, new Macros(), warnings);
		return new Program("a", sources, null, new PackProperties("", "", warnings), warnings);
	}

	@Test
	void everythingThatIsDrawnIntoChanges() {
		var changed = Pictures.changedBy(Pictures.FAR_DEPTH, Stream.of(drawing("07"), null, drawing("2")));
		for (var name : List.of("colortex0", "gcolor", "colortex7", "gaux4", "colorimg7", "gnormal", "dhDepthTex", "dhDepthTex0")) {
			assertTrue(Pictures.isOne(name) && changed.test(name), name);
		}
		for (var name : List.of("colortex1", "gdepth", "gaux1", "colortex12", "depthtex0", "dhDepthTex1")) {
			assertTrue(Pictures.isOne(name) && !changed.test(name), name);
		}
		var near = Pictures.changedBy(Pictures.ANY_DEPTH, Stream.of(drawing("0")));
		assertTrue(List.of("depthtex0", "depthtex2", "gdepthtex", "dhDepthTex1", "dhDepthTex").stream().allMatch(near));
		for (var name : List.of("gtexture", "noisetex", "shadowtex0", "colortexture", "shadowcolor0")) {
			assertFalse(Pictures.isOne(name) || near.test(name), name);
		}
	}
}
