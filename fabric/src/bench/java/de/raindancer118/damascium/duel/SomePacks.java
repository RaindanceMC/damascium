package de.raindancer118.damascium.duel;

import de.raindancer118.damascium.shaders.Feature;
import de.raindancer118.damascium.shaders.ShaderPack;
import de.raindancer118.damascium.shaders.StandardMacros;
import de.raindancer118.damascium.ui.ShaderPacks;
import java.io.IOException;
import java.nio.file.Path;
import java.util.EnumSet;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

/** Packs for {@link Show} to choose from, without drawing with any of them. */
final class SomePacks implements ShaderPacks {
	/** Shows the settings of this shader pack, too, without drawing with it: {@code -Dduel.packs=/path/to/Pack.zip}. */
	private static final String PACK = System.getProperty("duel.packs", "");
	static final boolean ARE_WANTED = !PACK.isEmpty();

	private final Map<String, String> saved = new HashMap<>();
	private final Set<String> prepared = new HashSet<>();
	private String selected = "";

	@Override
	public List<String> packs() {
		return List.of("A shader pack with a name that goes on and on until it does not fit any more, not even on the whole page.zip",
				Path.of(PACK).getFileName().toString(), "Unpacked pack");
	}

	@Override
	public String selected() {
		return selected;
	}

	@Override
	public String last() {
		return "";
	}

	@Override
	public void select(String name) {
		selected = name;
	}

	@Override
	public ShaderPack open(String name) throws IOException {
		return ShaderPack.open(Path.of(PACK), saved,
				StandardMacros.of("1.21.1", "1.8.8", "LINUX", "4.6", "4.60", "NVIDIA", "", List.of()), EnumSet.allOf(Feature.class));
	}

	@Override
	public void change(String name, Map<String, String> values) {
		saved.putAll(values);
	}

	@Override
	public void apply() {}

	@Override
	public boolean isPrepared(String name) {
		return prepared.contains(name);
	}

	@Override
	public void prepare(String name, boolean on) {
		if (on) {
			prepared.add(name);
		} else {
			prepared.remove(name);
		}
	}

	@Override
	public void reload() {}

	@Override
	public String problem() {
		return selected.startsWith("Unpacked") ? "composite3.fsh line 118: 'shadowtex2' was not declared" : null;
	}
}
