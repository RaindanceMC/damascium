package de.raindancer118.damascium.ui;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertInstanceOf;
import static org.junit.jupiter.api.Assertions.assertNull;

import de.raindancer118.damascium.shaders.Macros;
import de.raindancer118.damascium.shaders.ShaderPack;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.stream.Collectors;
import java.util.stream.IntStream;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

class PackPageTest {
	@TempDir
	Path folder;
	private final Map<String, String> saved = new HashMap<>();
	private final List<String> entered = new ArrayList<>();
	private Set<String> watched = Set.of();

	private final ShaderPacks packs = new ShaderPacks() {
		@Override
		public List<String> packs() {
			return List.of("Pack.zip");
		}

		@Override
		public String selected() {
			return "Pack.zip";
		}

		@Override
		public String last() {
			return "";
		}

		@Override
		public void select(String name) {}

		@Override
		public ShaderPack open(String name) throws IOException {
			return ShaderPack.open(folder, saved, new Macros(Map.of()), Set.of());
		}

		@Override
		public void change(String name, Map<String, String> values) {
			saved.putAll(values);
		}

		@Override
		public void watch(Set<String> options) {
			watched = options;
		}

		@Override
		public void apply() {}

		@Override
		public boolean isPrepared(String name) {
			return false;
		}

		@Override
		public void prepare(String name, boolean on) {}

		@Override
		public void reload() {}

		@Override
		public String problem() {
			return null;
		}
	};

	@BeforeEach
	void pack() throws IOException {
		write("final.fsh", """
				#version 120
				#define FOG //Mist over the fields
				//#define BLOOM
				#define SHADOWS 2 //[0 1 2 3 4]
				#define STYLE 1 //[1 2]
				#ifdef FOG
				#endif
				#ifdef BLOOM
				#endif
				void main() {}
				""");
		write("shaders.properties", """
				profile.LOW=SHADOWS=0 !FOG
				profile.HIGH=SHADOWS=4 FOG
				screen=<profile> <empty> [LIGHT] STYLE
				screen.LIGHT=FOG BLOOM SHADOWS
				sliders=SHADOWS
				""");
		write("lang/en_US.lang", """
				screen.LIGHT=§eLight§r
				option.FOG=Fog
				option.STYLE=Style
				option.STYLE.comment=How it looks
				value.STYLE.1=Calm
				value.STYLE.2=Wild
				suffix.SHADOWS=§r chunks
				profile.LOW=Low
				""");
		write("lang/de_DE.lang", "value.STYLE.1=Ruhig\n");
	}

	private void write(String path, String text) throws IOException {
		var file = folder.resolve("shaders/" + path);
		Files.createDirectories(file.getParent());
		Files.writeString(file, text);
	}

	private PackPage page() throws IOException {
		return new PackPage(packs, "Pack.zip", "de_de", key -> key);
	}

	private Pages screen(PackPage page, String name) {
		return page.page(name, entered::add);
	}

	private static Option<?> find(Pages page, String name) {
		return page.groups().stream().flatMap(List::stream).filter(option -> option.name().equals(name)).findFirst().orElseThrow();
	}

	/** Only a number can become a uniform. */
	@Test
	void numbersOfTheOpenScreenAreWatched() throws IOException {
		var page = new PackPage(packs, "Pack.zip", "en_us", key -> key);
		page.page("LIGHT", screen -> {});
		assertEquals(Set.of("SHADOWS"), watched);
		page.page("", screen -> {});
		assertEquals(Set.of("STYLE"), watched);
	}

	@Test
	void standsWhereThePackWantsIt() throws IOException {
		var main = screen(page(), "");
		assertEquals("Pack", main.name());
		assertEquals(
				List.of(List.of("option.preset"), List.of("Light", "Style"),
						List.of("option.resetPack", "option.savePack", "option.loadPack")),
				main.groups().stream().map(group -> group.stream().map(Option::name).toList()).toList());
		((Option.Action) find(main, "Light")).change(true);
		assertEquals(List.of("LIGHT"), entered);
	}

	@Test
	void usesTheTextsOfThePack() throws IOException {
		var style = assertInstanceOf(Option.Pick.class, find(screen(page(), ""), "Style"));
		assertEquals("How it looks", style.about().text());
		assertEquals(List.of("1", "2"), style.choices());
		assertEquals("Ruhig", label(style, "1"));
		assertEquals("Wild", label(style, "2"));
		var light = screen(page(), "LIGHT");
		assertEquals("Light", light.name());
		assertEquals("Mist over the fields", find(light, "Fog").about().text());
		assertEquals("BLOOM", find(light, "BLOOM").name());
		assertEquals("2 chunks", ((Option.Range) find(light, "SHADOWS")).label().apply(2));
	}

	@SuppressWarnings("unchecked")
	private static String label(Option.Pick<?> pick, String value) {
		return ((Option.Pick<String>) pick).label().apply(value);
	}

	@Test
	void changesArriveInThePack() throws IOException {
		var light = screen(page(), "LIGHT");
		((Option.Toggle) find(light, "Fog")).change(false);
		((Option.Range) find(light, "SHADOWS")).change(3);
		assertEquals(Map.of("FOG", "false", "SHADOWS", "3"), saved);
		assertEquals(false, find(light, "Fog").value());
		assertEquals(3, find(light, "SHADOWS").value());
		((Option.Action) find(screen(page(), ""), "option.resetPack")).change(true);
		assertEquals(Map.of("FOG", "true", "SHADOWS", "2"), saved);
	}

	@Test
	@SuppressWarnings("unchecked")
	void theOwnMixComesBackAfterAProfile() throws IOException {
		saved.put("SHADOWS", "3");
		var profile = (Option.Pick<Object>) find(screen(page(), ""), "option.preset");
		assertNull(profile.value());
		assertEquals("preset.own", profile.label().apply(null));
		profile.change(profile.choices().getFirst());
		assertEquals("0", saved.get("SHADOWS"));
		assertEquals("Low", profile.label().apply(profile.value()));
		profile.change(null);
		assertEquals("3", saved.get("SHADOWS"));
		assertEquals("true", saved.get("FOG"));
		assertNull(profile.value());
	}

	/** So many profiles are on a slider. */
	@Test
	void theOwnMixIsBeforeTheFirstOfManyProfiles() throws IOException {
		var many = IntStream.range(0, 9).mapToObj(n -> "profile.P" + n + "=SHADOWS=" + n % 5 + " STYLE=" + (n < 5 ? 1 : 2) + "\n")
				.collect(Collectors.joining());
		write("shaders.properties", many + "screen=<profile> STYLE\n");
		saved.putAll(Map.of("SHADOWS", "7", "STYLE", "2"));
		var profile = assertInstanceOf(Option.Range.class, find(screen(page(), ""), "option.preset"));
		assertEquals(-1, profile.value());
		assertEquals(-1, profile.min());
		assertEquals("preset.own", profile.label().apply(profile.value()));
		profile.change(1);
		assertEquals("1", saved.get("SHADOWS"));
		assertEquals("P1", profile.label().apply(profile.value()));
		profile.change(-1);
		assertEquals("7", saved.get("SHADOWS"));
	}

	@Test
	void aFileBringsBackAllOfIt() throws IOException {
		saved.put("SHADOWS", "3");
		var file = folder.resolve("mine.txt");
		page().save(file);
		assertEquals(List.of("SHADOWS=3"), Files.readAllLines(file));
		saved.putAll(Map.of("SHADOWS", "1", "FOG", "false"));
		Files.writeString(file, "SHADOWS=3\nGONE=1\n");
		page().load(file);
		assertEquals(Map.of("FOG", "true", "SHADOWS", "3"), saved);
	}

	@Test
	void aValueThatIsNotInTheListCanBeSeen() throws IOException {
		saved.put("SHADOWS", "9");
		var shadows = (Option.Range) find(screen(page(), "LIGHT"), "SHADOWS");
		assertEquals("9 chunks", shadows.label().apply(shadows.value()));
	}
}
