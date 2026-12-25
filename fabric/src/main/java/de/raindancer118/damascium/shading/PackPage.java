package de.raindancer118.damascium.shading;

import de.raindancer118.damascium.shaders.ShaderPack;
import de.raindancer118.damascium.ui.ShaderPacks;
import java.io.IOException;
import java.util.List;
import java.util.Map;
import java.util.Set;

/** Lets the settings screen choose a pack. */
public final class PackPage implements ShaderPacks {
	private PackPage() {}

	public static void open() {
		ShaderPacks.connect(new PackPage());
	}

	@Override
	public List<String> packs() {
		return Shading.packs();
	}

	@Override
	public String selected() {
		return Shading.selected();
	}

	@Override
	public String last() {
		return Shading.last();
	}

	@Override
	public void select(String name) {
		Shading.select(name);
	}

	@Override
	public ShaderPack open(String name) throws IOException {
		return Shading.open(name);
	}

	@Override
	public void change(String name, Map<String, String> values) throws IOException {
		Shading.change(name, values);
	}

	@Override
	public void watch(Set<String> options) {
		Shading.watch(options);
	}

	@Override
	public void apply() {
		Shading.apply();
	}

	@Override
	public boolean isPrepared(String name) {
		return PackConfig.prepared().contains(name);
	}

	@Override
	public void prepare(String name, boolean on) {
		Shading.setPrepared(name, on);
	}

	@Override
	public void reload() {
		Shading.reload();
	}

	@Override
	public String problem() {
		return Shading.problem();
	}
}
