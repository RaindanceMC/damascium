package de.raindancer118.damascium.ui;

/** What stands behind a sheet while no world is running: the last place, or the forged steel if there is none yet. */
final class Backdrop {
	private Backdrop() {}

	/** @param sheet width of the sheet, or 0 without one */
	static void draw(Canvas canvas, float sheet) {
		var picture = LastPlace.picture();
		if (picture == null) {
			canvas.steel(SteelForge.FINISHED, 1);
		} else {
			canvas.picture(picture, LastPlace.isUpsideDown(), 0, 0, canvas.width, canvas.height, 1);
		}
		if (sheet > 0) {
			canvas.box(0, 0, sheet, canvas.height, 0, Palette.GROUND);
			canvas.box(sheet - 1, 0, 1, canvas.height, 0, Palette.LINE);
		}
	}
}
