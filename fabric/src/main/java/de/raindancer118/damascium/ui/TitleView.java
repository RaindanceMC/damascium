package de.raindancer118.damascium.ui;

import com.mojang.blaze3d.systems.RenderSystem;
import de.raindancer118.damascium.mixin.ui.AbstractWidgetAccessor;
import de.raindancer118.damascium.platform.Platform;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import net.minecraft.SharedConstants;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.AbstractWidget;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.components.LogoRenderer;
import net.minecraft.client.gui.screens.TitleScreen;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.contents.TranslatableContents;

/**
 * The title screen as a sheet next to the last place. Uses the buttons Minecraft and other mods have put on the screen and only arranges
 * and draws them anew, so nothing a mod adds gets lost.
 */
public final class TitleView {
	private static final float SHEET = WorldView.SHEET;
	private static final float MARGIN = 40;
	private static final float ROOM = SHEET - 2 * MARGIN;
	/** Of Minecraft's coarse units. Whatever is narrower has no text, but an icon. */
	private static final int MIN_TEXT_BUTTON_WIDTH = 40;
	private static final int SUBTITLE_COLOR = 0xFF3C4046;

	private final TitleScreen screen;
	/** Leads to the {@link LastPlace}, null if there is none. */
	private final Button continueButton;
	private final List<AbstractWidget> textButtons = new ArrayList<>();
	private final List<AbstractWidget> iconButtons = new ArrayList<>();
	private AbstractWidget credits;
	private AbstractWidget quit;
	private Set<AbstractWidget> sorted = Set.of();

	public TitleView(TitleScreen screen) {
		this.screen = screen;
		continueButton = LastPlace.name() == null ? null
				: Button.builder(Component.literal(Words.of("title.continue") + ": " + LastPlace.name()),
						button -> LastPlace.rejoin(screen)).build();
	}

	/** @return an extra button for the screen, or null */
	public Button extraButton() {
		return continueButton;
	}

	public void draw(GuiGraphics graphics, int mouseX, int mouseY, float partialTick) {
		var widgets = screen.children().stream().filter(AbstractWidget.class::isInstance).map(AbstractWidget.class::cast)
				.filter(widget -> widget.visible).toList();
		if (!sorted.equals(new HashSet<>(widgets))) {
			sort(widgets);
		}
		var canvas = new Canvas(graphics);
		Backdrop.draw(canvas, SHEET);
		drawLogo(canvas);
		float bottom = canvas.height - 100;
		float y = 148;
		if (continueButton != null) {
			drawContinue(canvas, y, mouseX, mouseY);
			y += 80;
		}
		float step = Math.clamp((bottom - y) / Math.max(1, textButtons.size()), 28, 42);
		for (var button : textButtons) {
			drawTextButton(canvas, button, y, step, mouseX, mouseY);
			y += step;
		}
		drawIconButtons(canvas, mouseX, mouseY, partialTick);
		if (quit != null) {
			drawQuit(canvas, mouseX, mouseY);
		}
		drawVersions(canvas, mouseX, mouseY);
		canvas.flushText();
		updateHover(widgets, mouseX, mouseY);
	}

	/** Where the buttons stood tells their order, so this happens before they are moved. */
	private void sort(List<AbstractWidget> widgets) {
		textButtons.clear();
		iconButtons.clear();
		for (var widget : widgets.stream().sorted(Comparator.comparingInt(AbstractWidget::getY).thenComparingInt(AbstractWidget::getX))
				.toList()) {
			switch (key(widget)) {
				case "title.credits" -> credits = widget;
				case "menu.quit" -> quit = widget;
				default -> {
					if (widget != continueButton) {
						(widget.getWidth() < MIN_TEXT_BUTTON_WIDTH ? iconButtons : textButtons).add(widget);
					}
				}
			}
		}
		sorted = new HashSet<>(widgets);
	}

	/** @return the name of its text in the language files, empty if it has none */
	private static String key(AbstractWidget widget) {
		return widget.getMessage().getContents() instanceof TranslatableContents text ? text.getKey() : "";
	}

	/** Moves a widget to where it is drawn, so that Minecraft sends it the clicks there. */
	private static void place(AbstractWidget widget, float x, float y, float w, float h) {
		int left = (int) Math.round(Canvas.toGui(x));
		int top = (int) Math.round(Canvas.toGui(y));
		widget.setPosition(left, top);
		widget.setWidth((int) Math.round(Canvas.toGui(x + w)) - left);
		widget.setHeight((int) Math.round(Canvas.toGui(y + h)) - top);
	}

	private static void drawLogo(Canvas canvas) {
		canvas.flushText();
		var pose = canvas.graphics.pose();
		pose.pushPose();
		float scale = (float) Canvas.toGui(ROOM + 16) / LogoRenderer.LOGO_WIDTH;
		pose.translate(Canvas.toGui(MARGIN - 6), Canvas.toGui(56), 0);
		pose.scale(scale, scale, 1);
		RenderSystem.enableBlend();
		canvas.graphics.blit(LogoRenderer.MINECRAFT_LOGO, 0, 0, 0, 0, 256, 44, 256, 64);
		pose.popPose();
	}

	private void drawContinue(Canvas canvas, float y, int mouseX, int mouseY) {
		place(continueButton, MARGIN, y, ROOM, 60);
		boolean isPointedAt = continueButton.isMouseOver(mouseX, mouseY) || continueButton.isFocused();
		canvas.box(MARGIN, y, ROOM, 60, 6, isPointedAt ? Palette.TEXT : Palette.STEEL);
		canvas.text(Words.of("title.continue"), MARGIN + 18, y + 26, 16, FontRaster.STRONG, Palette.ON_STEEL);
		canvas.text(canvas.ellipsize(LastPlace.name(), ROOM - 36, 13, FontRaster.TEXT), MARGIN + 18, y + 45, 13, FontRaster.TEXT,
				SUBTITLE_COLOR);
	}

	private static void drawTextButton(Canvas canvas, AbstractWidget widget, float y, float height, int mouseX, int mouseY) {
		place(widget, 0, y, SHEET, height);
		boolean isPointedAt = widget.active && (widget.isMouseOver(mouseX, mouseY) || widget.isFocused());
		if (isPointedAt) {
			canvas.box(MARGIN - 16, y + height / 2 - 10, 3, 20, 1.5F, Palette.STEEL);
		}
		int color = isPointedAt ? Palette.TEXT : Palette.TEXT_SOFT;
		canvas.text(canvas.ellipsize(Words.withoutDots(widget.getMessage().getString()), ROOM, 17, FontRaster.TEXT), MARGIN,
				y + height / 2 + 6, 17, FontRaster.TEXT, widget.active ? color : Palette.LINE_STRONG);
	}

	private void drawIconButtons(Canvas canvas, int mouseX, int mouseY, float partialTick) {
		float y = canvas.height - 92;
		float x = MARGIN;
		for (var widget : iconButtons) {
			var icon = switch (key(widget)) {
				case "options.language" -> Icon.LANGUAGE;
				case "options.accessibility", "accessibility.onboarding.accessibility.button" -> Icon.ACCESSIBILITY;
				default -> null;
			};
			if (icon != null) {
				place(widget, x - 8, y - 8, 36, 36);
				canvas.icon(icon, x, y, 20, textColor(widget, mouseX, mouseY));
				x += 44;
			} else {
				// Comes from another mod and draws its own picture
				canvas.flushText();
				widget.setPosition((int) Canvas.toGui(x - 8), (int) Canvas.toGui(y - 4));
				widget.render(canvas.graphics, mouseX, mouseY, partialTick);
				canvas.graphics.flush();
				x += (float) Canvas.toUnits(widget.getWidth()) + 8;
			}
		}
	}

	private static int textColor(AbstractWidget widget, int mouseX, int mouseY) {
		return widget.isMouseOver(mouseX, mouseY) || widget.isFocused() ? Palette.TEXT : Palette.TEXT_SOFT;
	}

	private void drawQuit(Canvas canvas, int mouseX, int mouseY) {
		float y = canvas.height - 92;
		var text = quit.getMessage().getString();
		float width = canvas.width(text, 15, FontRaster.TEXT) + 28;
		place(quit, SHEET - MARGIN - width, y - 8, width + 8, 36);
		int color = textColor(quit, mouseX, mouseY);
		canvas.icon(Icon.QUIT, SHEET - MARGIN - width, y + 1, 18, color);
		canvas.rightAligned(text, SHEET - MARGIN, y + 15, 15, FontRaster.TEXT, color);
	}

	private void drawVersions(Canvas canvas, int mouseX, int mouseY) {
		var versions = "Minecraft " + SharedConstants.getCurrentVersion().getName() + " · Damascium " + Platform.version();
		canvas.text(versions, MARGIN, canvas.height - 36, 12, FontRaster.TEXT, Palette.TEXT_FAINT);
		if (credits != null) {
			place(credits, MARGIN, canvas.height - 32, ROOM, 18);
			canvas.text(canvas.ellipsize(credits.getMessage().getString(), ROOM, 12, FontRaster.TEXT), MARGIN, canvas.height - 18, 12,
					FontRaster.TEXT, credits.isMouseOver(mouseX, mouseY) ? Palette.TEXT : Palette.TEXT_FAINT);
		}
	}

	/** Drawing itself is where a button notices the mouse and asks for its tooltip, for example why multiplayer is turned off. */
	private static void updateHover(List<AbstractWidget> widgets, int mouseX, int mouseY) {
		for (var widget : widgets) {
			var area = widget.getRectangle();
			boolean isHovered = mouseX >= area.left() && mouseX < area.right() && mouseY >= area.top() && mouseY < area.bottom();
			var inner = (AbstractWidgetAccessor) widget;
			inner.damascium$setHovered(isHovered);
			inner.damascium$tooltip().refreshTooltipForNextRenderPass(isHovered, widget.isFocused(), area);
		}
	}
}
