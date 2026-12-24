package de.raindancer118.damascium.ui;

import java.util.ArrayList;
import java.util.List;
import net.minecraft.client.Minecraft;
import net.minecraft.client.resources.sounds.SimpleSoundInstance;
import net.minecraft.sounds.SoundEvents;

/**
 * What a screen draws itself and can be clicked, besides the widgets of Minecraft. Every frame starts with an empty list and adds an area
 * for whatever it draws, so the two can never disagree about where something is.
 */
final class ClickAreas {
	private static final float BUTTON_HEIGHT = 40;

	/** A box in units of the {@link Canvas}, and what happens there. */
	record Area(float x, float y, float w, float h, Runnable action) {
		boolean contains(double px, double py) {
			return px >= x && px < x + w && py >= y && py < y + h;
		}
	}

	private final List<Area> areas = new ArrayList<>();

	void clear() {
		areas.clear();
	}

	void add(Area area) {
		areas.add(area);
	}

	/**
	 * Draws a button and adds its area.
	 *
	 * @param isPrimary true for the one that most players want
	 * @return its left edge
	 */
	float button(Canvas canvas, String text, float right, float y, boolean isPrimary, Runnable action, double mouseX, double mouseY) {
		float width = Math.round(canvas.width(text, 14, FontRaster.STRONG)) + 48;
		var area = new Area(right - width, y, width, BUTTON_HEIGHT, action);
		boolean isPointedAt = area.contains(mouseX, mouseY);
		if (isPrimary) {
			canvas.box(area.x, y, width, BUTTON_HEIGHT, 6, isPointedAt ? Palette.TEXT : Palette.STEEL);
		} else {
			canvas.box(area.x, y, width, BUTTON_HEIGHT, 6, isPointedAt ? Palette.RAISED : Palette.GROUND, Palette.LINE_STRONG, 1);
		}
		canvas.centered(text, area.x + width / 2, y + 25, 14, FontRaster.STRONG, isPrimary ? Palette.ON_STEEL : Palette.TEXT);
		add(area);
		return area.x;
	}

	/** @return whether something was there. It has made its sound and done its work by then */
	boolean click(double x, double y) {
		for (var area : areas) {
			if (area.contains(x, y)) {
				Minecraft.getInstance().getSoundManager().play(SimpleSoundInstance.forUI(SoundEvents.UI_BUTTON_CLICK, 1));
				area.action.run();
				return true;
			}
		}
		return false;
	}
}
