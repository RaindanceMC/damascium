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
 * The title screen as a sheet next to the last place. Uses the buttons Minecraft and other mods have put on the screen
 * and only arranges and draws them anew, so nothing a mod adds gets lost.
 */
public final class TitleView {
	private static final float SHEET = WorldView.SHEET;
	private static final float MARGIN = 40;
	private static final float ROOM = SHEET - 2 * MARGIN;

	private final TitleScreen screen;
	private final Button goBack;
	private final List<AbstractWidget> rows = new ArrayList<>();
	private final List<AbstractWidget> small = new ArrayList<>();
	private AbstractWidget credits;
	private AbstractWidget quit;
	private Set<AbstractWidget> arranged = Set.of();

	public TitleView(TitleScreen screen) {
		this.screen = screen;
		goBack = LastPlace.name() == null ? null
				: Button.builder(Component.literal(Words.of("title.continue") + ": " + LastPlace.name()),
						button -> LastPlace.goBack(screen)).build();
	}

	/** @return an extra button for the screen, or null */
	public Button extraButton() {
		return goBack;
	}

	private static String key(AbstractWidget widget) {
		return widget.getMessage().getContents() instanceof TranslatableContents text ? text.getKey() : "";
	}

	/** Where the buttons stood tells their order, so this happens before they are moved. */
	private void sort(List<AbstractWidget> widgets) {
		rows.clear();
		small.clear();
		for (var widget : widgets.stream().sorted(Comparator.comparingInt(AbstractWidget::getY).thenComparingInt(AbstractWidget::getX))
				.toList()) {
			switch (key(widget)) {
				case "title.credits" -> credits = widget;
				case "menu.quit" -> quit = widget;
				default -> {
					if (widget != goBack) {
						(widget.getWidth() < 40 ? small : rows).add(widget);
					}
				}
			}
		}
		arranged = new HashSet<>(widgets);
	}

	private static void put(AbstractWidget widget, float x, float y, float w, float h) {
		int left = (int) Math.round(Canvas.toGui(x));
		int top = (int) Math.round(Canvas.toGui(y));
		widget.setPosition(left, top);
		widget.setWidth((int) Math.round(Canvas.toGui(x + w)) - left);
		widget.setHeight((int) Math.round(Canvas.toGui(y + h)) - top);
	}

	public void draw(GuiGraphics graphics, int mouseX, int mouseY, float partialTick) {
		var widgets = screen.children().stream().filter(AbstractWidget.class::isInstance).map(AbstractWidget.class::cast)
				.filter(widget -> widget.visible).toList();
		if (!arranged.equals(new HashSet<>(widgets))) {
			sort(widgets);
		}
		var canvas = new Canvas(graphics);
		Backdrop.draw(canvas, SHEET);
		logo(canvas);
		float bottom = canvas.height - 100;
		float y = 148;
		if (goBack != null) {
			put(goBack, MARGIN, y, ROOM, 60);
			boolean over = goBack.isMouseOver(mouseX, mouseY) || goBack.isFocused();
			canvas.box(MARGIN, y, ROOM, 60, 6, over ? Palette.TEXT : Palette.STEEL);
			canvas.text(Words.of("title.continue"), MARGIN + 18, y + 26, 16, FontRaster.STRONG, Palette.ON_STEEL);
			canvas.text(canvas.fit(LastPlace.name(), ROOM - 36, 13, FontRaster.TEXT), MARGIN + 18, y + 45, 13, FontRaster.TEXT, 0xFF3C4046);
			y += 80;
		}
		float step = Math.clamp((bottom - y) / Math.max(1, rows.size()), 28, 42);
		for (var row : rows) {
			row(canvas, row, y, step, mouseX, mouseY);
			y += step;
		}
		tools(canvas, mouseX, mouseY, partialTick);
		canvas.settle();
		hover(widgets, mouseX, mouseY);
	}

	private void logo(Canvas canvas) {
		canvas.settle();
		var pose = canvas.graphics.pose();
		pose.pushPose();
		float scale = (float) Canvas.toGui(ROOM + 16) / LogoRenderer.LOGO_WIDTH;
		pose.translate(Canvas.toGui(MARGIN - 6), Canvas.toGui(56), 0);
		pose.scale(scale, scale, 1);
		RenderSystem.enableBlend();
		canvas.graphics.blit(LogoRenderer.MINECRAFT_LOGO, 0, 0, 0, 0, 256, 44, 256, 64);
		pose.popPose();
	}

	private static void row(Canvas canvas, AbstractWidget widget, float y, float height, int mouseX, int mouseY) {
		put(widget, 0, y, SHEET, height);
		boolean over = widget.active && (widget.isMouseOver(mouseX, mouseY) || widget.isFocused());
		if (over) {
			canvas.box(MARGIN - 16, y + height / 2 - 10, 3, 20, 1.5F, Palette.STEEL);
		}
		int color = !widget.active ? Palette.LINE_STRONG : over ? Palette.TEXT : Palette.TEXT_SOFT;
		canvas.text(canvas.fit(Words.label(widget.getMessage().getString()), ROOM, 17, FontRaster.TEXT), MARGIN, y + height / 2 + 6, 17,
				FontRaster.TEXT, color);
	}

	private void tools(Canvas canvas, int mouseX, int mouseY, float partialTick) {
		float y = canvas.height - 92;
		float x = MARGIN;
		for (var widget : small) {
			var icon = switch (key(widget)) {
				case "options.language" -> Icon.LANGUAGE;
				case "options.accessibility", "accessibility.onboarding.accessibility.button" -> Icon.ACCESSIBILITY;
				default -> null;
			};
			if (icon == null) {
				// Draws its own picture
				canvas.settle();
				widget.setPosition((int) Canvas.toGui(x - 8), (int) Canvas.toGui(y - 4));
				widget.render(canvas.graphics, mouseX, mouseY, partialTick);
				canvas.graphics.flush();
				x += (float) Canvas.toUnits(widget.getWidth()) + 8;
				continue;
			}
			put(widget, x - 8, y - 8, 36, 36);
			canvas.icon(icon, x, y, 20, widget.isMouseOver(mouseX, mouseY) || widget.isFocused() ? Palette.TEXT : Palette.TEXT_SOFT);
			x += 44;
		}
		if (quit != null) {
			var text = quit.getMessage().getString();
			float w = canvas.width(text, 15, FontRaster.TEXT) + 28;
			put(quit, SHEET - MARGIN - w, y - 8, w + 8, 36);
			int color = quit.isMouseOver(mouseX, mouseY) || quit.isFocused() ? Palette.TEXT : Palette.TEXT_SOFT;
			canvas.icon(Icon.QUIT, SHEET - MARGIN - w, y + 1, 18, color);
			canvas.rightAligned(text, SHEET - MARGIN, y + 15, 15, FontRaster.TEXT, color);
		}
		var versions = "Minecraft " + SharedConstants.getCurrentVersion().getName() + " · Damascium "
				+ Platform.version();
		canvas.text(versions, MARGIN, canvas.height - 36, 12, FontRaster.TEXT, Palette.TEXT_FAINT);
		if (credits != null) {
			put(credits, MARGIN, canvas.height - 32, ROOM, 18);
			canvas.text(canvas.fit(credits.getMessage().getString(), ROOM, 12, FontRaster.TEXT), MARGIN, canvas.height - 18, 12,
					FontRaster.TEXT, credits.isMouseOver(mouseX, mouseY) ? Palette.TEXT : Palette.TEXT_FAINT);
		}
	}

	/** Drawing itself is where a button notices the mouse and asks for its tooltip, for example why multiplayer is turned off. */
	private static void hover(List<AbstractWidget> widgets, int mouseX, int mouseY) {
		for (var widget : widgets) {
			var area = widget.getRectangle();
			boolean over = mouseX >= area.left() && mouseX < area.right() && mouseY >= area.top() && mouseY < area.bottom();
			var inner = (AbstractWidgetAccessor) widget;
			inner.damascium$setHovered(over);
			inner.damascium$tooltip().refreshTooltipForNextRenderPass(over, widget.isFocused(), area);
		}
	}
}
