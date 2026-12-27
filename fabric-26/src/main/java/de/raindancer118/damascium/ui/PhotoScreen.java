package de.raindancer118.damascium.ui;

import com.mojang.blaze3d.platform.InputConstants;
import de.raindancer118.damascium.Game;
import de.raindancer118.damascium.engine.Mood;
import de.raindancer118.damascium.helpers.PhotoCamera;
import de.raindancer118.damascium.shading.Shading;
import java.util.List;
import java.util.function.Consumer;
import java.util.function.Function;
import java.util.function.Supplier;
import net.minecraft.client.KeyMapping;
import net.minecraft.client.Minecraft;
import net.minecraft.client.Screenshot;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.input.KeyEvent;
import net.minecraft.client.input.MouseButtonEvent;
import net.minecraft.network.chat.Component;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/**
 * Takes pictures of the world without anything in front of it, from where the player wants, and larger than the window. Dragging turns the
 * camera, the keys for walking fly it, the wheel changes the field of view. In that time the panel gets out of the way.
 */
public final class PhotoScreen extends Screen {
	private static final Logger LOG = LoggerFactory.getLogger("Damascium");
	private static final float WIDTH = 460;
	private static final float EDGE = 24;
	private static final float FOOTER = 72;
	/** 8K. */
	private static final double MOST_PIXELS = 7680 * 4320;
	private static final int LARGEST = 4;
	/** What is behind something in one picture can be missing in the first after it. */
	private static final int SETTLING = 2;
	/** Shader packs mix the last pictures into the next. */
	private static final int SETTLING_WITH_PACK = 32;
	private static final int MINUTES_PER_STEP = 10;
	private static final int DEGREES_PER_NOTCH = 2;
	private static final long MESSAGE_NANOS = 6_000_000_000L;
	/** After a longer time the camera would jump. */
	private static final double LONGEST_FRAME = 0.1;

	/** What can still happen with a picture that somebody wants. */
	private enum Wish {
		NONE, ASKED,
		/** The player has read that it takes a moment. */
		TOLD
	}

	private final ClickAreas areas = new ClickAreas();
	private final RowList rows = new RowList();
	private PhotoCamera camera;
	private boolean wasGuiHidden;
	private int size = 2;
	private Wish wish = Wish.NONE;
	private String message = "";
	private long messageAt;
	private boolean isTurning;
	private long lastFrame = System.nanoTime();

	PhotoScreen() {
		super(Component.literal(Words.of("photo.title")));
	}

	@Override
	protected void init() {
		if (camera == null) {
			camera = PhotoCamera.open(minecraft);
			wasGuiHidden = Game.isHudHidden(minecraft);
			Game.hideHud(minecraft, true);
		}
		size = Math.min(size, largest());
		clearWidgets();
		rows.setGroups(List.of(options().stream().<Row<?, ?>>map(option -> addWidget(Row.of(option, (changed, before) -> {})))
				.toList()));
	}

	private List<Option<?>> options() {
		int step = MINUTES_PER_STEP;
		return List.of(
				range("photo.fieldOfView", 5, 110, 1, n -> n + "°", camera::degrees, camera::degrees),
				range("photo.tilt", -45, 45, 1, n -> n + "°", camera::tilt, camera::tilt),
				range("photo.time", 0, 24 * 60 / step - 1, 1, n -> "%02d:%02d".formatted(n * step / 60, n * step % 60),
						() -> camera.minutes() / step, n -> {
							camera.minutes(n * step);
							renewLight();
						}),
				range("photo.size", 1, largest(), 1, this::sizeText, () -> size, n -> size = n));
	}

	/** It only follows the ticks, and there are none in a paused world. */
	private void renewLight() {
		var renderer = minecraft.gameRenderer;
		renderer.lightmapRenderStateExtractor.tick();
		var sky = renderer.mainCamera().attributeProbe();
		// Would fade from the old light to the new one, as far as the current tick has come
		sky.reset();
		sky.tick(minecraft.level, renderer.mainCamera().position());
	}

	private static Option<?> range(String name, int min, int max, int step, Function<Integer, String> label, Supplier<Integer> get,
			Consumer<Integer> set) {
		return new Option.Range(Words.of(name), About.NOTHING, min, max, step, false, label, get, set);
	}

	private String sizeText(int size) {
		var window = minecraft.getWindow();
		return size * window.getWidth() + " × " + size * window.getHeight();
	}

	/** @return how many times as wide and high as the window a picture can be */
	private int largest() {
		var window = minecraft.getWindow();
		return largest(window.getWidth(), window.getHeight());
	}

	static int largest(int width, int height) {
		return Math.clamp((int) Math.sqrt(MOST_PIXELS / ((double) width * height)), 1, LARGEST);
	}

	@Override
	public void removed() {
		if (camera != null) {
			camera.close();
			camera = null;
			Game.hideHud(minecraft, wasGuiHidden);
		}
	}

	/** Not in the middle of drawing a picture for the window. */
	@Override
	public void tick() {
		if (wish == Wish.TOLD) {
			wish = Wish.NONE;
			takePicture();
		}
	}

	/** Draws the world as if the window was larger. */
	private void takePicture() {
		var window = minecraft.getWindow();
		int width = window.getWidth();
		int height = window.getHeight();
		try {
			enlarge(size * width, size * height);
			var renderer = minecraft.gameRenderer;
			for (int i = Shading.isOn() ? SETTLING_WITH_PACK : SETTLING; i > 0; i--) {
				renderer.update(minecraft.getDeltaTracker());
				renderer.extract(minecraft.getDeltaTracker(), true);
				Mood.next();
				renderer.renderLevel();
			}
			Screenshot.grab(minecraft.gameDirectory, renderer.mainRenderTarget(), text -> minecraft.execute(() -> tell(text)));
		} catch (RuntimeException failure) {
			LOG.warn("Cannot take a picture {} times as large as the window", size, failure);
			show(Words.of("photo.failed"));
		} finally {
			enlarge(width, height);
		}
	}

	private void enlarge(int width, int height) {
		minecraft.getWindow().setWidth(width);
		minecraft.getWindow().setHeight(height);
		minecraft.gameRenderer.resize(width, height);
	}

	/** In the chat its name can be clicked. */
	private void tell(Component text) {
		minecraft.showDebugChat(text);
		show(text.getString());
	}

	private void show(String text) {
		message = text;
		messageAt = System.nanoTime();
	}

	/** Nothing, the world is all there is to see. */
	@Override
	public void extractBackground(GuiGraphicsExtractor graphics) {}

	@Override
	public void extractRenderState(GuiGraphicsExtractor graphics) {
		boolean isMoving = move();
		var canvas = new Canvas(graphics);
		double mouseX = Canvas.toUnits(minecraft.mouseHandler.getScaledXPos(minecraft.getWindow()));
		double mouseY = Canvas.toUnits(minecraft.mouseHandler.getScaledYPos(minecraft.getWindow()));
		areas.clear();
		if (wish != Wish.NONE) {
			drawMessage(canvas, Words.of("photo.taking"));
			wish = Wish.TOLD;
		} else if (!isMoving && !isTurning) {
			drawPanel(canvas, mouseX, mouseY);
			if (System.nanoTime() - messageAt < MESSAGE_NANOS) {
				drawMessage(canvas, message);
			}
		}
	}

	private void drawPanel(Canvas canvas, double mouseX, double mouseY) {
		float listHeight = rows.rows().count() * Row.HEIGHT;
		float top = panelTop(canvas.height);
		canvas.box(EDGE, top, WIDTH, listHeight + FOOTER + 12, 8, Palette.GROUND, Palette.LINE, 1);
		rows.draw(canvas, EDGE, top + 12, EDGE + WIDTH, top + 12 + listHeight, mouseX, mouseY,
				minecraft.getLastInputType().isKeyboard() && getFocused() instanceof Row<?, ?>);
		float buttons = top + 12 + listHeight + 12;
		float right = EDGE + WIDTH - SettingsScreen.MARGIN;
		float left = areas.button(canvas, Words.of("photo.take"), right, buttons, true, this::askForPicture, mouseX, mouseY);
		areas.button(canvas, Words.of("settings.done"), left - 8, buttons, false, this::onClose, mouseX, mouseY);
	}

	private float panelTop(float screenHeight) {
		return screenHeight - EDGE - rows.rows().count() * Row.HEIGHT - FOOTER - 12;
	}

	private void drawMessage(Canvas canvas, String text) {
		if (text.isEmpty()) {
			return;
		}
		float width = canvas.width(text, 14, FontRaster.TEXT) + 40;
		canvas.box(canvas.width / 2 - width / 2, EDGE, width, 40, 6, Palette.GROUND, Palette.LINE, 1);
		canvas.centered(text, canvas.width / 2, EDGE + 25, 14, FontRaster.TEXT, Palette.TEXT);
	}

	private void askForPicture() {
		if (wish == Wish.NONE) {
			wish = Wish.ASKED;
			show("");
		}
	}

	/** @return whether the player flies at the moment */
	private boolean move() {
		long now = System.nanoTime();
		double seconds = Math.min(LONGEST_FRAME, (now - lastFrame) / 1e9);
		lastFrame = now;
		var options = minecraft.options;
		int forward = direction(options.keyUp, options.keyDown);
		int left = direction(options.keyLeft, options.keyRight);
		int up = direction(options.keyJump, options.keyShift);
		if (forward == 0 && left == 0 && up == 0) {
			return false;
		}
		camera.move(forward, left, up, isHeld(options.keySprint), seconds);
		return true;
	}

	private int direction(KeyMapping there, KeyMapping back) {
		return (isHeld(there) ? 1 : 0) - (isHeld(back) ? 1 : 0);
	}

	/** Minecraft only keeps track of its keys while there is no screen. */
	private boolean isHeld(KeyMapping mapping) {
		var key = InputConstants.getKey(mapping.saveString());
		return key.getType() == InputConstants.Type.KEYBOARD && !key.equals(InputConstants.UNKNOWN)
				&& InputConstants.isKeyDown(key.getValue());
	}

	private boolean isOnPanel(double guiX, double guiY) {
		double x = Canvas.toUnits(guiX);
		double y = Canvas.toUnits(guiY);
		return x >= EDGE && x < EDGE + WIDTH && y >= panelTop((float) Canvas.toUnits(height)) && y < Canvas.toUnits(height) - EDGE;
	}

	@Override
	public boolean mouseClicked(MouseButtonEvent event, boolean isDouble) {
		if (!isOnPanel(event.x(), event.y())) {
			isTurning = true;
			return true;
		}
		return event.isLeftMouse() && areas.click(Canvas.toUnits(event.x()), Canvas.toUnits(event.y()))
				|| super.mouseClicked(event, isDouble);
	}

	@Override
	public boolean mouseReleased(MouseButtonEvent event) {
		if (isTurning) {
			isTurning = false;
			return true;
		}
		return super.mouseReleased(event);
	}

	/** What is below the mouse stays below it. */
	@Override
	public boolean mouseDragged(MouseButtonEvent event, double right, double down) {
		if (isTurning) {
			double perPixel = (double) camera.degrees() / height;
			camera.turn(-right * perPixel, -down * perPixel);
			return true;
		}
		return super.mouseDragged(event, right, down);
	}

	@Override
	public boolean mouseScrolled(double x, double y, double sideways, double up) {
		camera.degrees(camera.degrees() - (int) Math.signum(up) * DEGREES_PER_NOTCH);
		return true;
	}

	@Override
	public boolean keyPressed(KeyEvent key) {
		if (key.isConfirmation()) {
			askForPicture();
			return true;
		}
		if (Keys.isPhoto(key)) {
			onClose();
			return true;
		}
		// Flies up, and must not press anything meanwhile
		return key.input() == InputConstants.KEY_SPACE || super.keyPressed(key);
	}
}
