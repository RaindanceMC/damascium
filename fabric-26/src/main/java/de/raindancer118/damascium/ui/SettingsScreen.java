package de.raindancer118.damascium.ui;

import com.mojang.blaze3d.platform.InputConstants;
import de.raindancer118.damascium.Game;
import de.raindancer118.damascium.Settings;
import de.raindancer118.damascium.Version;
import de.raindancer118.damascium.preview.Preview;
import de.raindancer118.damascium.preview.Stage;
import de.raindancer118.damascium.shading.Shading;
import de.raindancer118.damascium.ui.ClickAreas.Area;
import java.io.IOException;
import java.nio.file.Path;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Deque;
import java.util.List;
import java.util.Locale;
import java.util.Objects;
import java.util.Set;
import java.util.function.Predicate;
import java.util.function.Supplier;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.input.CharacterEvent;
import net.minecraft.client.input.KeyEvent;
import net.minecraft.client.input.MouseButtonEvent;
import net.minecraft.network.chat.Component;
import net.minecraft.util.StringUtil;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/**
 * The settings as a sheet on the left. The world keeps running next to it, so every change can be seen, and its price read, at once.
 *
 * <p>{@link Pages} says what there is to set, {@link RowList} shows the open page or what a search has found, and {@link Tip} tells what a
 * value costs. Values change at once, so there is nothing to confirm, but every change can be undone.
 */
public final class SettingsScreen extends Screen {
	private static final Logger LOG = LoggerFactory.getLogger("Damascium");
	/** Between the edges of the list and its rows. */
	static final float MARGIN = 32;
	private static final float SHEET = 760;
	private static final float NAVIGATION = 200;
	private static final float FOOTER = 64;
	private static final float HEADER = 76;
	/** Not each time, because it asks for many settings and looks into the folder of the packs. */
	private static final int CHECK_TICKS = 20;
	/** So much lower the list begins if there is a note above it. */
	private static final float NOTE_ROOM = 12;

	/** A step that can be undone. */
	private record Change<T>(Option<T> option, T before) {
		void undo() {
			option.change(before);
		}
	}

	private final Screen parent;
	private final Deque<Change<?>> changes = new ArrayDeque<>();
	private final ClickAreas areas = new ClickAreas();
	private final RowList rows = new RowList();
	private final Tip tip = new Tip();
	/** The pages that were opened from a page, the innermost first: the screens of a shader pack, for example. */
	private final Deque<Supplier<Pages>> innerPages = new ArrayDeque<>();
	private List<Pages> pages;
	/** Index of the chosen page. */
	private int page;
	/** The open page, which is an inner one if there are any. */
	private Pages shown;
	private String search = "";
	private PackFolder.State packState;
	private boolean hadOwnMix;
	/** Null as long as its screens are not open. */
	private PackPage packPage;
	private int ticks;
	private boolean startsAtPacks;
	/** What a frame took before the last change. */
	private double millisBefore;

	public SettingsScreen(Screen parent) {
		super(Component.literal(Words.of("settings.title")));
		this.parent = parent;
	}

	/** Opens the page of the shader packs first. */
	SettingsScreen startAtPacks() {
		startsAtPacks = true;
		return this;
	}

	/** Whether the window shows the landscape instead of the world, or in the main menu instead of the last place. */
	static boolean isPreview() {
		return Minecraft.getInstance().level == null ? Settings.get().previewInMenu : Settings.get().previewInWorld;
	}

	static void setPreview(boolean isPreview) {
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

	@Override
	protected void init() {
		Costs.stop();
		pages = Pages.all(this::openPack, this::openPrepared);
		if (startsAtPacks) {
			startsAtPacks = false;
			choosePage(Icon.SHADERS, false);
		}
		packState = PackFolder.state();
		hadOwnMix = PresetOptions.hasOwnMix(Settings.get());
		fill();
		setPreview(isPreview());
		Meter.setEnabled(minecraft.level != null);
		// Typing starts a search
		Version.takeText(minecraft, this, true);
	}

	@Override
	public void onClose() {
		Game.show(minecraft, parent);
	}

	@Override
	public void removed() {
		Version.takeText(minecraft, this, false);
		Costs.stop();
		leavePack();
		Preview.close();
		Preview.covered(0);
		Meter.setEnabled(false);
		minecraft.getWindow().changeFullscreenVideoMode();
		minecraft.options.save();
		Settings.get().save();
	}

	/** A pack that was just put into the folder, an error in it or a mix of the player's own should show up without closing the screen. */
	@Override
	public void tick() {
		Costs.tick(minecraft);
		if (++ticks % CHECK_TICKS != 0) {
			return;
		}
		var now = PackFolder.state();
		boolean hasOwnMix = PresetOptions.hasOwnMix(Settings.get());
		if (!Objects.equals(now, packState) || hasOwnMix != hadOwnMix) {
			if (now != null && !now.selected().equals(packState.selected())) {
				leavePack();
			}
			packState = now;
			hadOwnMix = hasOwnMix;
			Preview.changed();
			pages = Pages.all(this::openPack, this::openPrepared);
			float scroll = rows.scroll();
			fill();
			rows.setScroll(scroll);
		}
	}

	private void checkPacksNextTick() {
		ticks = -1;
	}

	private void choosePage(Icon icon, boolean isAdvanced) {
		for (int i = 0; i < pages.size(); i++) {
			if (pages.get(i).icon() == icon && pages.get(i).isAdvanced() == isAdvanced) {
				page = i;
			}
		}
	}

	/** From the everyday pages to the advanced ones, and back. */
	private void changeLevel() {
		boolean wasAdvanced = pages.get(page).isAdvanced();
		var now = pages.stream().filter(other -> other.isAdvanced() != wasAdvanced).findFirst().orElseThrow();
		open(pages.indexOf(now));
	}

	private void open(int index) {
		page = index;
		leavePack();
		search("");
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
				LOG.warn("Cannot copy {}", file, failure);
			}
		}
		leavePack();
		choosePage(Icon.SHADERS, false);
		search("");
		checkPacksNextTick();
	}

	private void openPack() {
		try {
			packPage = new PackPage(PackFolder.packs, PackFolder.packs.selected(), Words.language(), Words::of);
			choosePage(Icon.SHADERS, false);
			enterPackScreen("");
		} catch (IOException | RuntimeException broken) {
			// The page of the packs already tells what is wrong with it
			LOG.warn("Cannot read the settings of {}", PackFolder.packs.selected(), broken);
		}
	}

	private void enterPackScreen(String name) {
		enter(() -> packPage.page(name, this::enterPackScreen));
	}

	private void openPrepared() {
		choosePage(Icon.SHADERS, true);
		enter(() -> PackPages.prepared(PackFolder.packs));
	}

	private void enter(Supplier<Pages> inner) {
		innerPages.push(inner);
		// The way here may have been a search
		search("");
	}

	private void back() {
		innerPages.pop();
		if (innerPages.isEmpty()) {
			leavePack();
		}
		fill();
	}

	private void leavePack() {
		innerPages.clear();
		if (packPage != null) {
			packPage = null;
			PackFolder.packs.watch(Set.of());
			PackFolder.packs.apply();
		}
	}

	private void search(String text) {
		search = text;
		fill();
	}

	/** Makes the rows anew for the open page, or for what the search finds. */
	private void fill() {
		Costs.disturb();
		clearWidgets();
		shown = innerPages.isEmpty() ? pages.get(page) : innerPages.peek().get();
		var groups = new ArrayList<List<Row<?, ?>>>();
		if (search.isEmpty()) {
			addRows(groups, List.of(shown), option -> true);
		} else {
			// What only mentions the word comes after what is called like that
			addRows(groups, pages, option -> matchesSearch(option.name()));
			addRows(groups, pages, option -> !matchesSearch(option.name()) && matchesSearch(option.about().text()));
		}
		rows.setGroups(groups);
	}

	private boolean matchesSearch(String text) {
		return text.toLowerCase(Locale.ROOT).contains(search.toLowerCase(Locale.ROOT));
	}

	private void addRows(List<List<Row<?, ?>>> groups, List<Pages> from, Predicate<Option<?>> isWanted) {
		for (var page : from) {
			for (var group : page.groups()) {
				var wanted = new ArrayList<Row<?, ?>>();
				for (var option : group) {
					if (isWanted.test(option)) {
						wanted.add(addWidget(Row.of(option, this::onChange)));
					}
				}
				if (!wanted.isEmpty()) {
					groups.add(wanted);
				}
			}
		}
	}

	/** Moving a slider makes many changes, but only one step to undo. */
	@SuppressWarnings({"unchecked", "rawtypes"})
	private void onChange(Option<?> option, Object before) {
		Costs.stop();
		Preview.changed();
		if (shown.icon() == Icon.SHADERS) {
			// Another shader pack changes the page
			checkPacksNextTick();
		}
		if (changes.isEmpty() || changes.peek().option != option) {
			changes.push(new Change(option, before));
			if (Meter.medianMillis() > 0) {
				millisBefore = Meter.medianMillis();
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
		rows.rows().filter(row -> row.option == change.option).forEach(Row::startSettling);
		Meter.restart();
	}

	/** Nothing, {@link #extractRenderState} draws it. */
	@Override
	public void extractBackground(GuiGraphicsExtractor graphics) {}

	@Override
	public void extractRenderState(GuiGraphicsExtractor graphics) {
		var canvas = new Canvas(graphics);
		// More exact than the place Minecraft gives, which is a whole number of its coarse units
		double mouseX = Canvas.toUnits(minecraft.mouseHandler.getScaledXPos(minecraft.getWindow()));
		double mouseY = Canvas.toUnits(minecraft.mouseHandler.getScaledYPos(minecraft.getWindow()));
		Costs.frame();
		areas.clear();
		drawWindow(canvas);
		canvas.box(0, 0, SHEET, canvas.height, 0, Palette.GROUND);
		canvas.box(SHEET - 1, 0, 1, canvas.height, 0, Palette.LINE);
		drawNavigation(canvas, mouseX, mouseY);
		float listTop = drawHeader(canvas, mouseX, mouseY);
		boolean isByKeyboard = minecraft.getLastInputType().isKeyboard() && getFocused() instanceof Row<?, ?>;
		rows.draw(canvas, NAVIGATION, listTop, SHEET, canvas.height - FOOTER, mouseX, mouseY, isByKeyboard);
		drawFooter(canvas, mouseX, mouseY);
		tip.draw(canvas, rows.pointedAt(), mouseX, SHEET);
	}

	/** What is to be seen next to the sheet, behind a pane of glass. */
	private void drawWindow(Canvas canvas) {
		if (rows.pointedAt() != null) {
			Preview.stage(Stage.of(rows.pointedAt().option.about().key()));
		}
		Preview.covered(SHEET / canvas.width);
		var picture = Preview.picture();
		if (picture != null) {
			canvas.picture(picture, true, 0, 0, canvas.width, canvas.height, 1);
		} else if (minecraft.level == null) {
			Backdrop.draw(canvas, SHEET);
		}
		canvas.glass(SHEET);
	}

	private void drawNavigation(Canvas canvas, double mouseX, double mouseY) {
		canvas.icon(Icon.DAMASCIUM, 24, 20, 28, Palette.TEXT);
		canvas.text("Damascium", 60, 40, 17, FontRaster.STRONG, Palette.TEXT);
		drawSearchField(canvas);
		float y = HEADER + 52;
		boolean isAdvanced = pages.get(page).isAdvanced();
		for (int i = 0; i < pages.size(); i++) {
			if (pages.get(i).isAdvanced() == isAdvanced) {
				drawPageLink(canvas, i, y, mouseX, mouseY);
				y += 40;
			}
		}
		drawLevelLink(canvas, isAdvanced, mouseX, mouseY);
		canvas.box(NAVIGATION, 0, 1, canvas.height, 0, Palette.LINE);
	}

	private void drawSearchField(Canvas canvas) {
		canvas.box(20, HEADER, NAVIGATION - 32, 36, 6, Palette.GROUND, search.isEmpty() ? Palette.LINE_STRONG : Palette.STEEL, 1);
		canvas.icon(Icon.SEARCH, 30, HEADER + 10, 16, Palette.TEXT_FAINT);
		if (search.isEmpty()) {
			canvas.text(canvas.ellipsize(Words.of("settings.search"), NAVIGATION - 76, 14, FontRaster.TEXT), 54, HEADER + 23, 14,
					FontRaster.TEXT, Palette.TEXT_FAINT);
			return;
		}
		float length = canvas.text(canvas.ellipsize(search, NAVIGATION - 96, 14, FontRaster.TEXT), 54, HEADER + 23, 14, FontRaster.TEXT,
				Palette.TEXT);
		canvas.box(54 + length + 1, HEADER + 10, 1, 16, 0, Palette.TEXT);
		canvas.icon(Icon.CLOSE, NAVIGATION - 34, HEADER + 11, 14, Palette.TEXT_SOFT);
		areas.add(new Area(NAVIGATION - 42, HEADER, 30, 36, () -> search("")));
	}

	private void drawPageLink(Canvas canvas, int index, float y, double mouseX, double mouseY) {
		var area = new Area(12, y, NAVIGATION - 24, 36, () -> open(index));
		boolean isActive = search.isEmpty() && index == page;
		int color = isActive || area.contains(mouseX, mouseY) ? Palette.TEXT : Palette.TEXT_SOFT;
		if (isActive) {
			canvas.box(12, y + 8, 3, 20, 1.5F, Palette.STEEL);
		}
		canvas.icon(pages.get(index).icon(), 28, y + 9, 18, color);
		canvas.text(pages.get(index).name(), 58, y + 23, 15, isActive ? FontRaster.STRONG : FontRaster.TEXT, color);
		areas.add(area);
	}

	/** Below the pages, to the others. */
	private void drawLevelLink(Canvas canvas, boolean isAdvanced, double mouseX, double mouseY) {
		var area = new Area(12, canvas.height - FOOTER + 14, NAVIGATION - 24, 36, this::changeLevel);
		int color = area.contains(mouseX, mouseY) ? Palette.TEXT : Palette.TEXT_SOFT;
		float baseline = canvas.height - FOOTER + 37;
		if (isAdvanced) {
			canvas.text("‹", 34, baseline, 15, FontRaster.TEXT, color);
			canvas.text(Words.of("settings.back"), 58, baseline, 15, FontRaster.TEXT, color);
		} else {
			canvas.icon(Icon.SETTINGS, 28, canvas.height - FOOTER + 23, 18, color);
			canvas.text(Words.of("settings.advanced"), 58, baseline, 15, FontRaster.TEXT, color);
			canvas.rightAligned("›", NAVIGATION - 24, baseline, 15, FontRaster.TEXT, color);
		}
		areas.add(area);
	}

	/**
	 * The name of the page with its note, or the word that is searched for.
	 *
	 * @return where the list begins
	 */
	private float drawHeader(Canvas canvas, double mouseX, double mouseY) {
		float left = NAVIGATION + MARGIN;
		float right = SHEET - MARGIN;
		boolean isSearch = !search.isEmpty();
		float titleEnd = right;
		if (!isSearch && !innerPages.isEmpty()) {
			titleEnd = areas.button(canvas, Words.of("settings.back"), right, 16, false, this::back, mouseX, mouseY) - 16;
		}
		float titleWidth = canvas.text(canvas.ellipsize(isSearch ? search : shown.name(), titleEnd - left, 24, FontRaster.STRONG), left, 42,
				24,
				FontRaster.STRONG, Palette.TEXT);
		if (rows.isEmpty()) {
			canvas.text(Words.of("settings.none", search), left, HEADER + 27, 15, FontRaster.TEXT, Palette.TEXT_SOFT);
		}
		var note = isSearch ? "" : shown.note();
		if (canvas.width(note, 13, FontRaster.TEXT) <= titleEnd - left - titleWidth - 24) {
			canvas.rightAligned(note, titleEnd, 42, 13, FontRaster.TEXT, Palette.TEXT_SOFT);
			return HEADER;
		}
		canvas.text(canvas.ellipsize(note, right - left, 13, FontRaster.TEXT), left, 65, 13, FontRaster.TEXT, Palette.TEXT_SOFT);
		return HEADER + NOTE_ROOM;
	}

	private void drawFooter(Canvas canvas, double mouseX, double mouseY) {
		float top = canvas.height - FOOTER;
		canvas.box(NAVIGATION + 1, top, SHEET - NAVIGATION - 2, 1, 0, Palette.LINE);
		if (Preview.coversWorld()) {
			// These frames say nothing about the world
			Meter.restart();
		} else if (minecraft.level != null) {
			drawFrameTime(canvas, NAVIGATION + MARGIN, top + 38);
		}
		float left = areas.button(canvas, Words.of("settings.done"), SHEET - MARGIN, top + 12, true, this::onClose, mouseX, mouseY);
		if (!changes.isEmpty()) {
			areas.button(canvas, Words.of("settings.undo"), left - 8, top + 12, false, this::undo, mouseX, mouseY);
		}
	}

	/** What a frame takes now, and what it took before the last change. */
	private void drawFrameTime(Canvas canvas, float x, float baseline) {
		double millis = Meter.medianMillis();
		if (Costs.areRunning() || rows.rows().anyMatch(Row::isSettling)) {
			Meter.restart();
		}
		boolean isKnown = millis > 0;
		var time = isKnown ? Words.of("settings.frame", Words.hundredths(millis)) : Words.of("settings.measuring");
		float length = canvas.text(time, x, baseline, 15, FontRaster.STRONG, isKnown ? Palette.TEXT : Palette.TEXT_FAINT);
		if (millisBefore > 0) {
			canvas.text(Words.of("settings.before", Words.hundredths(millisBefore)), x + length + 12, baseline, 14, FontRaster.TEXT,
					Palette.TEXT_FAINT);
		}
	}

	@Override
	public boolean mouseClicked(MouseButtonEvent event, boolean isDouble) {
		return event.isLeftMouse() && areas.click(Canvas.toUnits(event.x()), Canvas.toUnits(event.y()))
				|| super.mouseClicked(event, isDouble);
	}

	@Override
	public boolean mouseScrolled(double x, double y, double sideways, double up) {
		rows.scrollBy((float) -up);
		return true;
	}

	/** Typing starts a search, wherever the focus is. */
	@Override
	public boolean charTyped(CharacterEvent typed) {
		if (!StringUtil.isAllowedChatCharacter(typed.codepoint()) || typed.codepoint() == ' ' && search.isEmpty()) {
			return false;
		}
		search(search + typed.codepointAsString());
		return true;
	}

	@Override
	public boolean keyPressed(KeyEvent key) {
		if (handlesKey(key)) {
			return true;
		}
		// Space belongs to the search once it has begun
		if (key.input() == InputConstants.KEY_SPACE && !search.isEmpty()) {
			return false;
		}
		if (super.keyPressed(key)) {
			if (getFocused() instanceof Row<?, ?> row) {
				rows.reveal(row);
			}
			return true;
		}
		return false;
	}

	/** @return whether the key means something to the screen itself, which has happened then */
	private boolean handlesKey(KeyEvent key) {
		if (key.input() == InputConstants.KEY_BACKSPACE && !search.isEmpty()) {
			search(search.substring(0, search.offsetByCodePoints(search.length(), -1)));
		} else if (key.isEscape() && !search.isEmpty()) {
			search("");
		} else if (key.isEscape() && !innerPages.isEmpty()) {
			back();
		} else if (Version.isUndo(key)) {
			undo();
		} else {
			return false;
		}
		return true;
	}
}
