package de.raindancer118.damascium.ui;

/** Glyphs of icons.ttf, built by tools/ui/fonts.py. */
enum Icon {
	DAMASCIUM(0xF000), PLAY(0xE13C), SETTINGS(0xE245), LANGUAGE(0xE0FE), ACCESSIBILITY(0xE297), QUIT(0xE10E), SEARCH(0xE151), WORLD(0xE0E8),
	LAND(0xE231),
	QUALITY(0xE0F6), DISPLAY(0xE11D), HAMMER(0xE0EC), CLOSE(0xE1B2), SHADERS(0xE178), DETAILS(0xE1BF), EXTRAS(0xE29C), LIVING(0xE2DE),
	ATMOSPHERE(0xE088);

	/** The one letter that draws it in {@link FontRaster#ICONS}. */
	final String text;

	Icon(int codePoint) {
		text = Character.toString(codePoint);
	}
}
