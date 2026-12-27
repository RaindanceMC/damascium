package de.raindancer118.damascium.engine;

import static org.junit.jupiter.api.Assertions.assertFalse;

import de.raindancer118.damascium.shading.Texts;
import java.util.ArrayList;
import java.util.List;
import org.junit.jupiter.api.Test;

/** What goes in front of the programs of a pack is not read by a compiler first, but by us, and we do not know every directive. */
class PackTextsTest {
	private static void read(String file, List<String> words) {
		for (int some = 0; some < 1 << words.size(); some++) {
			var defines = new ArrayList<String>();
			for (int i = 0; i < words.size(); i++) {
				if ((some >> i & 1) != 0) {
					defines.add(words.get(i));
				}
			}
			var text = Texts.lines(ShaderTexts.whole(file, defines.toArray(String[]::new)));
			assertFalse(text.contains("#"), file + " " + defines);
		}
	}

	@Test
	void everyKindCanBeRead() {
		read("pack.glsl", List.of("DAMASCIUM_PLACED", "DAMASCIUM_FEEDBACK", "DAMASCIUM_SHADOW"));
		read("farpack.glsl", List.of("DAMASCIUM_FEEDBACK", "PLANTS"));
	}
}
