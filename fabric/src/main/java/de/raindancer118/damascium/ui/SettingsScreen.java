package de.raindancer118.damascium.ui;

import de.raindancer118.damascium.Settings;
import de.raindancer118.damascium.preview.Preview;
import de.raindancer118.damascium.preview.Stage;
import de.raindancer118.damascium.shading.Shading;
import java.io.IOException;
import java.nio.file.Path;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Deque;
import java.util.List;
import java.util.Locale;
import java.util.Objects;
import java.util.function.Predicate;
import java.util.function.Supplier;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.Component;
import org.lwjgl.glfw.GLFW;
import org.slf4j.LoggerFactory;

/** A sheet on the left. The world keeps running next to it, so every change can be seen, and its price read, at once. */
public final class SettingsScreen extends Screen {
	private static final float SHEET = 760;
	private static final float NAVIGATION = 200;
	private static final float MARGIN = 32;
	private static final float FOOTER = 64;
	private static final float HEADER = 76;
	private static final float GROUP_GAP = 28;

	private record Change<T>(Option<T> option, T before) {
		void undo() {
			option.change(before);
		}
	}

	private record Area(float x, float y, float w, float h, Runnable action) {
		boolean has(double px, double py) {
			return px >= x && px < x + w && py >= y && py < y + h;
		}
	}

	private final Screen parent;
	private final Deque<Change<?>> changes = new ArrayDeque<>();
	private final List<Area> areas = new ArrayList<>();
	private List<Pages> pages;
	private Pages shown;
	private int page;
	private String search = "";
	private List<List<Row<?, ?>>> groups = List.of();
	private float scroll;
	private float scrollRoom;
	private double before;
	private final Tip tip = new Tip();
	private Row<?, ?> hovered;
	private PackFolder.State shaderPacks;
	/** Null as long as its screens are not open */
	private PackPage packPage;
	/** The pages that were opened from a page, each one inside of the one below: the screens of a shader pack, for example */
	private final Deque<Supplier<Pages>> inside = new ArrayDeque<>();
	private int ticks;
	private boolean startsAtPacks;

	public SettingsScreen(Screen parent) {
		super(Component.literal(Words.of("settings.title")));
		this.parent = parent;
	}

	@Override
	protected void init() {
		pages = Pages.all(this::openPack, this::openPrepared);
		if (startsAtPacks) {
			startsAtPacks = false;
			choosePage(Icon.SHADERS);
		}
		shaderPacks = PackFolder.state();
		fill();
		Meter.watch(minecraft.level != null);
		look(isPreview());
	}

	/** A pack that was just put into the folder, or an error in it, should show up without closing the screen. */
	@Override
	public void tick() {
		if (++ticks % 20 != 0) {
			return;
		}
		var now = PackFolder.state();
		if (!Objects.equals(now, shaderPacks)) {
			if (!now.selected().equals(shaderPacks.selected())) {
				leavePack();
			}
			shaderPacks = now;
			Preview.changed();
			pages = Pages.all(this::openPack, this::openPrepared);
			float before = scroll;
			fill();
			scroll = before;
		}
	}

	/** Shows the shader packs. */
	SettingsScreen atPacks() {
		startsAtPacks = true;
		return this;
	}

	private void choosePage(Icon icon) {
		page = Math.max(0, pages.stream().map(Pages::icon).toList().indexOf(icon));
	}

	/** Shader packs, and in the settings of a pack also a file with others. */
	@Override
	public void onFilesDrop(List<Path> files) {
		if (PackFolder.packs == null) {
			return;
		}
		for (var file : files) {
			if (packPage != null && file.toString().endsWith(".txt")) {
				packPage.load(file);
				return;
			}
			try {
				PackFolder.add(file, Shading.folder());
			} catch (IOException failure) {
				LoggerFactory.getLogger("Damascium").warn("Cannot copy {}", file, failure);
			}
		}
		leavePack();
		choosePage(Icon.SHADERS);
		search("");
		ticks = -1;
	}

	private void openPack() {
		try {
			packPage = new PackPage(PackFolder.packs, PackFolder.packs.selected(), Words.language(), Words::of);
			choosePage(Icon.SHADERS);
			enterPack("");
		} catch (IOException | RuntimeException broken) {
			// The page of the packs already tells what is wrong with it
			LoggerFactory.getLogger("Damascium").warn("Cannot read the settings of {}", PackFolder.packs.selected(), broken);
		}
	}

	private void openPrepared() {
		choosePage(Icon.SHADERS);
		enter(() -> Pages.prepared(PackFolder.packs));
	}

	private void enterPack(String screen) {
		enter(() -> packPage.page(screen, this::enterPack));
	}

	private void enter(Supplier<Pages> page) {
		inside.push(page);
		// The way here may have been a search
		search("");
	}

	private void back() {
		inside.pop();
		if (inside.isEmpty()) {
			leavePack();
		}
		fill();
	}

	/** Its options only count from here on, so that nobody has to wait after each of them. */
	private void leavePack() {
		inside.clear();
		if (packPage != null) {
			packPage = null;
			PackFolder.packs.apply();
		}
	}

	/** What is shown while nobody searches. */
	private Pages current() {
		return inside.isEmpty() ? pages.get(page) : inside.peek().get();
	}

	private void fill() {
		clearWidgets();
		scroll = 0;
		hovered = null;
		groups = new ArrayList<>();
		shown = current();
		if (search.isEmpty()) {
			add(List.of(shown), option -> true);
			return;
		}
		// What only mentions the word comes after what is called like that
		add(pages, option -> contains(option.name()));
		add(pages, option -> !contains(option.name()) && contains(option.about().text()));
	}

	private boolean contains(String text) {
		return text.toLowerCase(Locale.ROOT).contains(search.toLowerCase(Locale.ROOT));
	}

	private void add(List<Pages> from, Predicate<Option<?>> wanted) {
		for (var page : from) {
			for (var group : page.groups()) {
				var rows = new ArrayList<Row<?, ?>>();
				for (var option : group) {
					if (wanted.test(option)) {
						rows.add(addWidget(Row.of(option, this::changed)));
					}
				}
				if (!rows.isEmpty()) {
					groups.add(rows);
				}
			}
		}
	}

	@SuppressWarnings({"unchecked", "rawtypes"})
	private void changed(Option<?> option, Object value) {
		Preview.changed();
		if (shown.icon() == Icon.SHADERS) {
			// Another shader pack changes the page, so look at once
			ticks = -1;
		}
		if (changes.isEmpty() || changes.peek().option != option) {
			changes.push(new Change(option, value));
			if (Meter.millis() > 0) {
				before = Meter.millis();
			}
		}
		Meter.restart();
	}

	private void undo() {
		if (changes.isEmpty()) {
			return;
		}
		var change = changes.pop();
		change.undo();
		Preview.changed();
		if (packPage == null && PackFolder.packs != null) {
			PackFolder.packs.apply();
		}
		groups.stream().flatMap(List::stream).filter(row -> row.option == change.option).forEach(Row::settle);
		Meter.restart();
	}

	@Override
	public void renderBackground(GuiGraphics graphics, int mouseX, int mouseY, float partialTick) {}

	@Override
	public void render(GuiGraphics graphics, int guiX, int guiY, float partialTick) {
		var canvas = new Canvas(graphics);
		double mouseX = Canvas.toUnits(minecraft.mouseHandler.xpos() * width / minecraft.getWindow().getScreenWidth());
		double mouseY = Canvas.toUnits(minecraft.mouseHandler.ypos() * height / minecraft.getWindow().getScreenHeight());
		areas.clear();
		window(canvas);
		canvas.box(0, 0, SHEET, canvas.height, 0, Palette.GROUND);
		canvas.box(SHEET - 1, 0, 1, canvas.height, 0, Palette.LINE);
		navigation(canvas, mouseX, mouseY);
		list(canvas, mouseX, mouseY);
		footer(canvas, mouseX, mouseY);
		tip.draw(canvas, hovered, mouseX, SHEET);
		canvas.settle();
	}

	/** Whether the window shows the landscape instead of the world, or in the main menu instead of the last place. */
	static boolean isPreview() {
		return Minecraft.getInstance().level == null ? Settings.get().previewInMenu : Settings.get().previewInWorld;
	}

	static void look(boolean isPreview) {
		if (Minecraft.getInstance().level == null) {
			Settings.get().previewInMenu = isPreview;
		} else {
			Settings.get().previewInWorld = isPreview;
		}
		if (isPreview) {
			Preview.open();
		} else {
			Preview.close();
		}
	}

	private void window(Canvas canvas) {
		if (hovered != null) {
			Preview.stage(Stage.of(hovered.option.about().key()));
		}
		Preview.covered(SHEET / canvas.width);
		int picture = Preview.picture();
		if (picture != 0) {
			canvas.still(picture, 0, 0, canvas.width, canvas.height, 1);
		} else if (minecraft.level == null) {
			Backdrop.draw(canvas, SHEET);
		}
		canvas.glass(SHEET);
	}

	private void navigation(Canvas canvas, double mouseX, double mouseY) {
		canvas.icon(Icon.DAMASCIUM, 24, 20, 28, Palette.TEXT);
		canvas.text("Damascium", 60, 40, 17, FontRaster.STRONG, Palette.TEXT);
		canvas.box(20, HEADER, NAVIGATION - 32, 36, 6, Palette.GROUND, search.isEmpty() ? Palette.LINE_STRONG : Palette.STEEL, 1);
		canvas.icon(Icon.SEARCH, 30, HEADER + 10, 16, Palette.TEXT_FAINT);
		if (search.isEmpty()) {
			canvas.text(canvas.fit(Words.of("settings.search"), NAVIGATION - 76, 14, FontRaster.TEXT), 54, HEADER + 23, 14, FontRaster.TEXT,
					Palette.TEXT_FAINT);
		} else {
			float end = canvas.text(canvas.fit(search, NAVIGATION - 96, 14, FontRaster.TEXT), 54, HEADER + 23, 14, FontRaster.TEXT,
					Palette.TEXT);
			canvas.box(54 + end + 1, HEADER + 10, 1, 16, 0, Palette.TEXT);
			canvas.icon(Icon.CLOSE, NAVIGATION - 34, HEADER + 11, 14, Palette.TEXT_SOFT);
			areas.add(new Area(NAVIGATION - 42, HEADER, 30, 36, () -> search("")));
		}
		float y = HEADER + 52;
		for (int i = 0; i < pages.size(); i++) {
			int index = i;
			var area = new Area(12, y, NAVIGATION - 24, 36, () -> {
				page = index;
				leavePack();
				search("");
			});
			boolean active = search.isEmpty() && i == page;
			int color = active ? Palette.TEXT : area.has(mouseX, mouseY) ? Palette.TEXT : Palette.TEXT_SOFT;
			if (active) {
				canvas.box(12, y + 8, 3, 20, 1.5F, Palette.STEEL);
			}
			canvas.icon(pages.get(i).icon(), 28, y + 9, 18, color);
			canvas.text(pages.get(i).name(), 58, y + 23, 15, active ? FontRaster.STRONG : FontRaster.TEXT, color);
			areas.add(area);
			y += 40;
		}
		canvas.box(NAVIGATION, 0, 1, canvas.height, 0, Palette.LINE);
	}

	private void list(Canvas canvas, double mouseX, double mouseY) {
		float left = NAVIGATION + MARGIN;
		float right = SHEET - MARGIN;
		float bottom = canvas.height - FOOTER;
		var note = search.isEmpty() ? shown.note() : "";
		float title = right;
		if (search.isEmpty() && !inside.isEmpty()) {
			title = button(canvas, Words.of("settings.back"), right, 16, false, this::back, mouseX, mouseY) - 16;
		}
		float named = canvas.text(canvas.fit(search.isEmpty() ? shown.name() : search, title - left, 24, FontRaster.STRONG), left, 42, 24,
				FontRaster.STRONG, Palette.TEXT);
		boolean isBeside = canvas.width(note, 13, FontRaster.TEXT) <= title - left - named - 24;
		float header = HEADER + (isBeside ? 0 : 12);
		if (isBeside) {
			canvas.rightAligned(note, title, 42, 13, FontRaster.TEXT, Palette.TEXT_SOFT);
		} else {
			canvas.text(canvas.fit(note, right - left, 13, FontRaster.TEXT), left, 65, 13, FontRaster.TEXT, Palette.TEXT_SOFT);
		}
		if (groups.isEmpty()) {
			canvas.text(Words.of("settings.none", search), left, HEADER + 27, 15, FontRaster.TEXT, Palette.TEXT_SOFT);
		}
		float content = -GROUP_GAP;
		for (var group : groups) {
			content += GROUP_GAP;
			for (var row : group) {
				content += row.height();
			}
		}
		scrollRoom = Math.max(0, content - (bottom - header));
		scroll = Math.clamp(scroll, 0, scrollRoom);
		hovered = null;
		boolean isByKeyboard = minecraft.getLastInputType().isKeyboard() && getFocused() instanceof Row<?, ?>;
		float y = header - scroll;
		for (var group : groups) {
			for (var row : group) {
				row.place(left, y, right, header, bottom);
				if (isByKeyboard ? row.isFocused() : row.isMouseOver(Canvas.toGui(mouseX), Canvas.toGui(mouseY))) {
					hovered = row;
				}
				y += row.height();
			}
			y += GROUP_GAP;
		}
		canvas.clip(NAVIGATION + 1, header, SHEET - NAVIGATION - 2, bottom - header, () -> {
			for (var group : groups) {
				for (var row : group) {
					if (row.top < bottom && row.top + row.height() > header) {
						row.draw(canvas, mouseX, mouseY);
						if (row != group.getLast()) {
							canvas.box(left, row.top + row.height() - 1, right - left, 1, 0, Palette.RAISED);
						}
					}
				}
			}
		});
		if (scrollRoom > 0) {
			float track = bottom - header;
			float length = Math.max(24, track * track / (track + scrollRoom));
			canvas.box(SHEET - 10, header + (track - length) * scroll / scrollRoom, 4, length, 2, Palette.LINE);
		}
	}

	private void footer(Canvas canvas, double mouseX, double mouseY) {
		float top = canvas.height - FOOTER;
		canvas.box(NAVIGATION + 1, top, SHEET - NAVIGATION - 2, 1, 0, Palette.LINE);
		float x = NAVIGATION + MARGIN;
		if (Preview.coversWorld()) {
			// These frames say nothing about the world
			Meter.restart();
		} else if (minecraft.level != null) {
			double now = Meter.millis();
			if (groups.stream().flatMap(List::stream).anyMatch(Row::isSettling)) {
				Meter.restart();
			}
			var time = now > 0 ? Words.of("settings.frame", number(now)) : Words.of("settings.measuring");
			x += canvas.text(time, x, top + 38, 15, FontRaster.STRONG, now > 0 ? Palette.TEXT : Palette.TEXT_FAINT);
			if (before > 0) {
				canvas.text(Words.of("settings.before", number(before)), x + 12, top + 38, 14, FontRaster.TEXT, Palette.TEXT_FAINT);
			}
		}
		float right = SHEET - MARGIN;
		right = button(canvas, Words.of("settings.done"), right, top + 12, true, this::onClose, mouseX, mouseY);
		if (!changes.isEmpty()) {
			button(canvas, Words.of("settings.undo"), right - 8, top + 12, false, this::undo, mouseX, mouseY);
		}
	}

	private float button(Canvas canvas, String text, float right, float y, boolean primary, Runnable action, double mouseX, double mouseY) {
		float w = Math.round(canvas.width(text, 14, FontRaster.STRONG)) + 48;
		var area = new Area(right - w, y, w, 40, action);
		boolean over = area.has(mouseX, mouseY);
		if (primary) {
			canvas.box(area.x, y, w, 40, 6, over ? Palette.TEXT : Palette.STEEL);
		} else {
			canvas.box(area.x, y, w, 40, 6, over ? Palette.RAISED : Palette.GROUND, Palette.LINE_STRONG, 1);
		}
		canvas.centered(text, area.x + w / 2, y + 25, 14, FontRaster.STRONG, primary ? Palette.ON_STEEL : Palette.TEXT);
		areas.add(area);
		return area.x;
	}

	private String number(double value) {
		return String.format(Locale.forLanguageTag(minecraft.getLanguageManager().getSelected().replace('_', '-')), "%.2f", value);
	}

	private void search(String text) {
		search = text;
		fill();
	}

	@Override
	public boolean mouseClicked(double guiX, double guiY, int button) {
		if (button == 0) {
			double x = Canvas.toUnits(guiX);
			double y = Canvas.toUnits(guiY);
			for (var area : List.copyOf(areas)) {
				if (area.has(x, y)) {
					minecraft.getSoundManager().play(net.minecraft.client.resources.sounds.SimpleSoundInstance
							.forUI(net.minecraft.sounds.SoundEvents.UI_BUTTON_CLICK, 1));
					area.action.run();
					return true;
				}
			}
		}
		return super.mouseClicked(guiX, guiY, button);
	}

	@Override
	public boolean mouseScrolled(double x, double y, double sideways, double up) {
		scroll = Math.clamp(scroll - (float) up * Row.HEIGHT, 0, scrollRoom);
		return true;
	}

	@Override
	public boolean charTyped(char typed, int modifiers) {
		if (Character.isISOControl(typed) || typed == ' ' && search.isEmpty()) {
			return false;
		}
		search(search + typed);
		return true;
	}

	@Override
	public boolean keyPressed(int key, int scan, int modifiers) {
		if (key == GLFW.GLFW_KEY_BACKSPACE && !search.isEmpty()) {
			search(search.substring(0, search.length() - 1));
			return true;
		}
		if (key == GLFW.GLFW_KEY_ESCAPE && !search.isEmpty()) {
			search("");
			return true;
		}
		if (key == GLFW.GLFW_KEY_ESCAPE && !inside.isEmpty()) {
			back();
			return true;
		}
		if (key == GLFW.GLFW_KEY_Z && hasControlDown()) {
			undo();
			return true;
		}
		// Space belongs to the search once it has begun
		if (key == GLFW.GLFW_KEY_SPACE && !search.isEmpty()) {
			return false;
		}
		if (super.keyPressed(key, scan, modifiers)) {
			if (getFocused() instanceof Row<?, ?> row) {
				reveal(row);
			}
			return true;
		}
		return false;
	}

	private void reveal(Row<?, ?> row) {
		scroll += Math.min(0, row.top - row.clipTop) + Math.max(0, row.top + row.height() - row.clipBottom);
	}

	@Override
	public void onClose() {
		minecraft.setScreen(parent);
	}

	@Override
	public void removed() {
		leavePack();
		Preview.close();
		Preview.covered(0);
		Meter.watch(false);
		minecraft.getWindow().changeFullscreenVideoMode();
		minecraft.options.save();
		Settings.get().save();
	}
}
