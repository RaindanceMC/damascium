package de.raindancer118.damascium.ui;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import de.raindancer118.damascium.Settings;
import java.io.IOException;
import java.lang.reflect.Field;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.TreeSet;
import java.util.regex.Pattern;
import java.util.stream.Stream;
import net.minecraft.locale.Language;
import org.junit.jupiter.api.Test;
import org.objectweb.asm.ClassReader;

/** The pages need a running game, so this reads what they are made of. */
class PagesTest {
	private static final Path UI = Path.of("src/main/java/de/raindancer118/damascium/ui");

	/** Whoever finds a setting on two pages wonders which one counts. */
	@Test
	void everyOptionIsOnOnePage() throws IOException {
		var seen = new HashSet<String>();
		var option = Pattern.compile("(?:own|explained|explanation|Option\\.\\w+|About\\.of)\\(\"([a-zA-Z]+)\"");
		for (var match : option.matcher(Files.readString(UI.resolve("Pages.java"))).results().toList()) {
			assertTrue(seen.add(match.group(1)), match.group(1));
		}
		assertTrue(seen.size() > 70, "only " + seen.size());
	}

	/** They change the picture, so there has to be a way to them. */
	@Test
	void everySettingOfDistantLandHasAnOption() throws IOException {
		var page = Files.readString(UI.resolve("LandPages.java"));
		// This one only belongs to servers
		var missing = Stream.of(Settings.class.getFields()).map(Field::getName)
				.filter(name -> name.matches("horizon.*|.*Horizon|.*Border") && !name.equals("sendsHorizon"))
				.filter(name -> !page.contains("settings." + name)).toList();
		assertEquals(List.of(), missing);
	}

	/** The switch for our renderer does nothing with a shader pack, and nobody should have to find that out. */
	@Test
	void packsSayThatTheyNeedOurTerrain() {
		assertEquals("note.packTerrain", Pages.whoDraws(true, true));
		assertEquals("note.replaced", Pages.whoDraws(false, true));
		assertEquals("", Pages.whoDraws(false, false));
	}

	@Test
	void packsSayThatTheyLeaveOutDistantHorizons() {
		assertEquals("note.packHorizon", Pages.whoIsMissing(true, true));
		assertEquals("", Pages.whoIsMissing(true, false));
		assertEquals("", Pages.whoIsMissing(false, true));
	}

	/**
	 * Minecraft drops the ones that it no longer shows itself, although they are still in its file. Looks at what was compiled, because the
	 * code of older versions has other names in it.
	 */
	@Test
	void minecraftHasTheTextsWeBorrow() throws Exception {
		var missing = new TreeSet<String>();
		var classes = Path.of(Pages.class.getResource("Pages.class").toURI()).getParent();
		try (var files = Files.list(classes)) {
			for (var file : files.filter(Files::isRegularFile).toList()) {
				var code = new ClassReader(Files.readAllBytes(file));
				var room = new char[code.getMaxStringLength()];
				for (int i = 1; i < code.getItemCount(); i++) {
					int at = code.getItem(i);
					// A text in the code, which the byte in front of it says
					if (at > 0 && code.readByte(at - 1) == 8 && code.readUTF8(at, room) instanceof String key
							&& key.matches("options(\\.[a-zA-Z]+)+") && !Language.getInstance().has(key)) {
						missing.add(key);
					}
				}
			}
		}
		assertEquals(Set.of(), missing);
	}
}
