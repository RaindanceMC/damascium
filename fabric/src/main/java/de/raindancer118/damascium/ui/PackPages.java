package de.raindancer118.damascium.ui;

import de.raindancer118.damascium.Preset;
import de.raindancer118.damascium.Settings;
import de.raindancer118.damascium.shading.Preparation;
import java.util.ArrayList;
import java.util.List;

/** The settings for shader packs, but for what a pack itself offers, see {@link PackPage}. */
final class PackPages {
	/** In the order of ColorSpace. */
	private static final List<String> COLOR_SPACES = List.of("sRGB", "DCI-P3", "Display P3", "Rec. 2020", "Adobe RGB");

	private PackPages() {}

	static Pages everyday(Settings settings, ShaderPacks packs, Runnable openPackSettings) {
		var problem = packs.problem() == null ? "" : Words.of("note.problem", packs.problem().replaceAll("\\s+", " "));
		var choices = new ArrayList<Option<?>>();
		choices.add(new Option.Entry(Words.of("option.noShaders"), About.NOTHING, () -> "", "", packs::selected, packs::select));
		for (var name : packs.packs()) {
			var info = !problem.isEmpty() && name.equals(packs.selected()) ? problem : "";
			choices.add(new Option.Entry(PackFolder.label(name), About.textOnly(info), () -> PackFolder.progress(name), name,
					packs::selected, packs::select));
		}
		var actions = new ArrayList<Option<?>>();
		if (!packs.selected().isEmpty()) {
			actions.add(Pages.action("packSettings", "value.open", openPackSettings));
		}
		actions.add(Pages.action("shaderFolder", "value.open", PackFolder::openFolder));
		actions.add(Pages.action("reloadShaders", "value.reload", packs::reload));
		return new Pages(Words.of("page.shaders"), problem, Icon.SHADERS, List.of(choices, actions, List.of(
				Pages.own("shaderResolution", 50, 100, 5, n -> n + " %", () -> settings.shaderResolution, n -> settings.shaderResolution = n),
				Pages.own("shadowDistance", 0, Preset.EVERYWHERE, 1, n -> Pages.chunksUpTo(n, "value.off", "value.pack"),
						() -> settings.shadowDistance, n -> settings.shadowDistance = n))));
	}

	static Pages advanced(Settings settings, ShaderPacks packs, Runnable openPrepared) {
		var others = new ArrayList<Option<?>>();
		others.add(Pages.own("prepareShaders", () -> settings.prepareShaders, value -> {
			settings.prepareShaders = value;
			Preparation.start();
		}));
		if (settings.prepareShaders && packs.packs().size() > 1) {
			others.add(Pages.action("preparedPacks", "value.choose", openPrepared));
		}
		others.add(Pages.own("colorSpace", 0, COLOR_SPACES.size() - 1, 1, COLOR_SPACES::get, () -> settings.colorSpace,
				n -> settings.colorSpace = n));
		return new Pages(Words.of("page.shaders"), "", Icon.SHADERS, List.of(others));
	}

	/** Which packs are prepared besides the chosen one. */
	static Pages prepared(ShaderPacks packs) {
		var others = packs.packs().stream().filter(name -> !name.equals(packs.selected()))
				.<Option<?>>map(name -> new Option.Toggle(PackFolder.label(name), About.NOTHING, () -> PackFolder.progress(name),
						() -> packs.isPrepared(name), on -> packs.prepare(name, on)))
				.toList();
		return new Pages(Words.of("page.prepared"), "", Icon.SHADERS, List.of(others));
	}
}
