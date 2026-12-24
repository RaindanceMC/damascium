package de.raindancer118.damascium.ui;

import de.raindancer118.damascium.shaders.ShaderPack;
import java.io.IOException;
import java.util.List;
import java.util.Map;

/** What the page for shader packs asks of whoever draws with them. As long as nobody is connected, there is no such page. */
public interface ShaderPacks {
	/** @return names of the files and folders in shaderpacks that can be chosen */
	List<String> packs();

	/** @return one of them, or an empty text for none */
	String selected();

	/** @return the one that was selected before none was, or an empty text */
	String last();

	/**
	 * Called on the render thread.
	 *
	 * @param name empty for none
	 */
	void select(String name);

	/** For its menu, options and profiles. The caller closes it. */
	ShaderPack open(String name) throws IOException;

	/** Changes these options of a pack and keeps the others. The picture only follows with {@link #apply}. */
	void change(String name, Map<String, String> values) throws IOException;

	/** Draws with the options as they are now, which takes a while if the programs have to be compiled again. */
	void apply();

	/** @return whether its programs are compiled before it is chosen */
	boolean isPrepared(String name);

	void prepare(String name, boolean on);

	/** Reads the chosen pack from its folder again. */
	void reload();

	/** @return why the chosen pack cannot be drawn with, null if it can */
	String problem();

	/** From now on there is a page for shader packs, which asks these. */
	static void connect(ShaderPacks packs) {
		PackFolder.packs = packs;
	}
}
