package de.raindancer118.damascium.ui;

import de.raindancer118.damascium.shaders.ShaderPack;
import java.io.IOException;
import java.util.List;
import java.util.Map;
import java.util.Set;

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

	/** Changes these options of a pack and keeps the others. If it is the chosen one, the picture follows. */
	void change(String name, Map<String, String> values) throws IOException;

	/**
	 * The player can change these options of the chosen pack now, and wants to see at once what they do.
	 * @param options empty if there are none any more
	 */
	default void watch(Set<String> options) {}

	/** The player is done with changing options. */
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
