package de.raindancer118.damascium.ui;

import java.util.function.BiConsumer;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.AbstractWidget;
import net.minecraft.client.gui.narration.NarratedElementType;
import net.minecraft.client.gui.narration.NarrationElementOutput;
import net.minecraft.network.chat.CommonComponents;
import net.minecraft.network.chat.Component;
import org.lwjgl.glfw.GLFW;

/**
 * One setting with its control. The subclasses at the end are the controls, one for each kind of {@link Option}.
 *
 * <p>A row is a widget of Minecraft for the keyboard and the narrator, but draws itself on a {@link Canvas} and keeps its place in the
 * units of that.
 */
abstract class Row<T, O extends Option<T>> extends AbstractWidget {
	/** Room for the control and the name next to it. */
	static final float HEIGHT = 44;
	/** So much wider than the row is what reacts to the mouse, and the frame around the focused one. */
	private static final float OUTSET = 12;
	private static final float GAP = 16;
	private static final float NAME_SIZE = 15;
	private static final float VALUE_SIZE = 14;
	private static final float STATE_SIZE = 12;
	/** Of the controls that have a text inside. */
	private static final float BOX_HEIGHT = 32;
	private static final long SETTLING_NANOS = 500_000_000;

	final O option;
	private final BiConsumer<Option<?>, Object> onChange;
	private boolean isSettling;
	private long changedAt;
	float left;
	float top;
	float right;
	/** Only what is inside of the list can be clicked. */
	float clipTop;
	float clipBottom;

	private Row(O option, BiConsumer<Option<?>, Object> onChange) {
		super(0, 0, 0, 0, Component.literal(option.name()));
		this.option = option;
		this.onChange = onChange;
	}

	/** @param onChange gets the option and the value it had before */
	static Row<?, ?> of(Option<?> option, BiConsumer<Option<?>, Object> onChange) {
		return switch (option) {
			case Option.Toggle toggle -> new Switch(toggle, onChange);
			case Option.Range range -> new Slider(range, onChange);
			case Option.Pick<?> pick -> new Choices<>(pick, onChange);
			case Option.Entry entry -> new RadioButton(entry, onChange);
			case Option.Action action -> new PushButton(action, onChange);
		};
	}

	float height() {
		return HEIGHT;
	}

	/** @param clipTop upper edge of the visible part of the list */
	void place(float left, float top, float right, float clipTop, float clipBottom) {
		this.left = left;
		this.top = top;
		this.right = right;
		this.clipTop = clipTop;
		this.clipBottom = clipBottom;
		setX((int) Canvas.toGui(left));
		setY((int) Canvas.toGui(top));
		setWidth((int) Canvas.toGui(right - left));
		setHeight((int) Canvas.toGui(height()));
	}

	void change(T value) {
		var before = option.value();
		if (value.equals(before)) {
			return;
		}
		option.change(value);
		startSettling();
		onChange.accept(option, before);
	}

	void startSettling() {
		isSettling = true;
		changedAt = System.nanoTime();
	}

	/** @return whether the last change may not have arrived in the picture yet */
	boolean isSettling() {
		if (isSettling) {
			var game = Minecraft.getInstance();
			if (game.level != null && !game.levelRenderer.hasRenderedAllSections()) {
				changedAt = System.nanoTime();
			}
			isSettling = System.nanoTime() - changedAt < SETTLING_NANOS;
		}
		return isSettling;
	}

	void draw(Canvas canvas, double mouseX, double mouseY) {
		if (isFocused() && Minecraft.getInstance().getLastInputType().isKeyboard()) {
			canvas.box(left - OUTSET, top + 2, right - left + 2 * OUTSET, height() - 4, 6, Palette.TRANSPARENT, Palette.STEEL, 2);
		}
		float nameEnd = drawControl(canvas, mouseX, mouseY) - GAP;
		canvas.text(canvas.ellipsize(option.name(), nameEnd - left, NAME_SIZE, FontRaster.TEXT), left, top + HEIGHT / 2 + 5, NAME_SIZE,
				FontRaster.TEXT, Palette.TEXT);
	}

	/** @return the left edge of what was drawn, where the room for the name ends */
	abstract float drawControl(Canvas canvas, double mouseX, double mouseY);

	/**
	 * Writes a text to the left of the control, smaller than a value.
	 *
	 * @param control its left edge
	 * @return the left edge of the text, or that of the control if there is none
	 */
	float drawState(Canvas canvas, String state, float control) {
		return drawBeside(canvas, state, control, STATE_SIZE);
	}

	float drawBeside(Canvas canvas, String text, float control, float size) {
		if (text.isEmpty()) {
			return control;
		}
		canvas.rightAligned(text, control - GAP, top + HEIGHT / 2 + 5, size, FontRaster.TEXT, Palette.TEXT_SOFT);
		return control - GAP - canvas.width(text, size, FontRaster.TEXT);
	}

	/** @return of the value below the mouse, or of the current one. null if it has none */
	Effect effect(double mouseX) {
		return option.about().effect().apply(option.value());
	}

	/** @return the current value for the narrator */
	abstract String valueText();

	@Override
	public boolean isMouseOver(double guiX, double guiY) {
		double x = Canvas.toUnits(guiX);
		double y = Canvas.toUnits(guiY);
		return x >= left - OUTSET && x < right + OUTSET && y >= Math.max(top, clipTop) && y < Math.min(top + height(), clipBottom);
	}

	@Override
	protected boolean clicked(double guiX, double guiY) {
		return isMouseOver(guiX, guiY);
	}

	/** Nothing, {@link #draw} does it. */
	@Override
	protected void renderWidget(GuiGraphics graphics, int mouseX, int mouseY, float partialTick) {}

	@Override
	protected void updateWidgetNarration(NarrationElementOutput output) {
		output.add(NarratedElementType.TITLE, Component.literal(option.name() + ": " + valueText()));
		var effect = option.about().effect().apply(option.value());
		output.add(NarratedElementType.HINT, Component.literal((effect == null ? "" : effect.narration() + " ") + option.about().text()));
	}

	private static boolean isActivation(int key) {
		return key == GLFW.GLFW_KEY_ENTER || key == GLFW.GLFW_KEY_SPACE || key == GLFW.GLFW_KEY_KP_ENTER;
	}

	/** @return 1 for the arrow to the right, -1 for the one to the left, 0 for all other keys */
	private static int direction(int key) {
		return switch (key) {
			case GLFW.GLFW_KEY_RIGHT -> 1;
			case GLFW.GLFW_KEY_LEFT -> -1;
			default -> 0;
		};
	}

	/** A row that does one thing, wherever it is clicked. */
	private abstract static class Pressable<T, O extends Option<T>> extends Row<T, O> {
		private Pressable(O option, BiConsumer<Option<?>, Object> onChange) {
			super(option, onChange);
		}

		abstract void press();

		@Override
		public void onClick(double x, double y) {
			press();
		}

		@Override
		public boolean keyPressed(int key, int scan, int modifiers) {
			if (isActivation(key)) {
				press();
				return true;
			}
			return false;
		}
	}

	/** For a value that is on or off. */
	private static final class Switch extends Pressable<Boolean, Option.Toggle> {
		private static final float SWITCH_WIDTH = 44;
		private static final float SWITCH_HEIGHT = 24;
		private static final float KNOB = 18;

		private Switch(Option.Toggle option, BiConsumer<Option<?>, Object> onChange) {
			super(option, onChange);
		}

		@Override
		float drawControl(Canvas canvas, double mouseX, double mouseY) {
			boolean isOn = option.value();
			float x = right - SWITCH_WIDTH;
			float y = top + (HEIGHT - SWITCH_HEIGHT) / 2;
			if (isOn) {
				canvas.box(x, y, SWITCH_WIDTH, SWITCH_HEIGHT, SWITCH_HEIGHT / 2, Palette.STEEL);
			} else {
				canvas.box(x, y, SWITCH_WIDTH, SWITCH_HEIGHT, SWITCH_HEIGHT / 2, Palette.GROUND, Palette.LINE_STRONG, 1);
			}
			canvas.box(isOn ? x + SWITCH_WIDTH - 3 - KNOB : x + 3, y + 3, KNOB, KNOB, KNOB / 2,
					isOn ? Palette.ON_STEEL : Palette.TEXT_SOFT);
			return drawState(canvas, option.state().get(), x);
		}

		@Override
		void press() {
			change(!option.value());
		}

		@Override
		String valueText() {
			return CommonComponents.optionStatus(option.value()).getString();
		}
	}

	/** For a number. */
	private static final class Slider extends Row<Integer, Option.Range> {
		private static final float TRACK_WIDTH = 180;
		private static final float KNOB_RADIUS = 8;
		/** The value below the mouse as long as it is not applied, otherwise null. */
		private Integer held;

		private Slider(Option.Range option, BiConsumer<Option<?>, Object> onChange) {
			super(option, onChange);
		}

		private int shownValue() {
			return held != null ? held : option.value();
		}

		@Override
		boolean isSettling() {
			return held != null || super.isSettling();
		}

		@Override
		float drawControl(Canvas canvas, double mouseX, double mouseY) {
			float x = right - TRACK_WIDTH;
			float middle = top + HEIGHT / 2;
			int range = Math.max(1, option.max() - option.min());
			float share = Math.clamp((shownValue() - option.min()) / (float) range, 0, 1);
			float knob = x + KNOB_RADIUS + share * (TRACK_WIDTH - 2 * KNOB_RADIUS);
			canvas.box(x, middle - 2, TRACK_WIDTH, 4, 2, Palette.LINE);
			canvas.box(x, middle - 2, knob - x, 4, 2, Palette.STEEL);
			canvas.box(knob - KNOB_RADIUS, middle - KNOB_RADIUS, 2 * KNOB_RADIUS, 2 * KNOB_RADIUS, KNOB_RADIUS, Palette.STEEL,
					Palette.GROUND, 2);
			return drawState(canvas, option.state().get(), drawBeside(canvas, valueText(), x, VALUE_SIZE));
		}

		@Override
		Effect effect(double mouseX) {
			return option.about().effect().apply(shownValue());
		}

		private void moveKnob(double guiX) {
			double share = (Canvas.toUnits(guiX) - (right - TRACK_WIDTH + KNOB_RADIUS)) / (TRACK_WIDTH - 2 * KNOB_RADIUS);
			int steps = (int) Math.round(share * (option.max() - option.min()) / option.step());
			int value = Math.clamp((long) option.min() + (long) steps * option.step(), option.min(), option.max());
			if (option.appliesOnRelease()) {
				held = value;
			} else {
				change(value);
			}
		}

		@Override
		public void onClick(double x, double y) {
			if (Canvas.toUnits(x) >= right - TRACK_WIDTH - KNOB_RADIUS) {
				moveKnob(x);
			}
		}

		@Override
		protected void onDrag(double x, double y, double dragX, double dragY) {
			moveKnob(x);
		}

		@Override
		public void onRelease(double x, double y) {
			if (held != null) {
				int value = held;
				held = null;
				change(value);
			}
		}

		@Override
		public boolean keyPressed(int key, int scan, int modifiers) {
			int direction = direction(key);
			if (direction == 0) {
				return false;
			}
			change(Math.clamp((long) option.value() + (long) direction * option.step(), option.min(), option.max()));
			return true;
		}

		@Override
		String valueText() {
			return option.label().apply(shownValue());
		}
	}

	/** For a few values that stand next to each other in a box. */
	private static final class Choices<T> extends Row<T, Option.Pick<T>> {
		private static final int MIN_PADDING = 12;
		private static final int MAX_PADDING = 24;
		/** Between the choices and the box around them. */
		private static final float INSET = 2;
		/** Where the choices begin when they were last drawn, and where the last one ends. */
		private float[] edges = {};

		private Choices(Option.Pick<T> option, BiConsumer<Option<?>, Object> onChange) {
			super(option, onChange);
		}

		@Override
		float drawControl(Canvas canvas, double mouseX, double mouseY) {
			var choices = option.choices();
			edges = layout(canvas);
			float x = edges[0] - INSET;
			float y = top + (HEIGHT - BOX_HEIGHT) / 2;
			canvas.box(x, y, right - x, BOX_HEIGHT, 6, Palette.RAISED);
			var value = option.value();
			for (int i = 0; i < choices.size(); i++) {
				boolean isChosen = choices.get(i).equals(value);
				boolean isPointedAt = mouseX >= edges[i] && mouseX < edges[i + 1] && mouseY >= y && mouseY < y + BOX_HEIGHT;
				if (isChosen) {
					canvas.box(edges[i], y + INSET, edges[i + 1] - edges[i], BOX_HEIGHT - 2 * INSET, 4, Palette.STEEL);
				}
				int color = isPointedAt ? Palette.TEXT : Palette.TEXT_SOFT;
				canvas.centered(option.label().apply(choices.get(i)), (edges[i] + edges[i + 1]) / 2, y + 21, VALUE_SIZE, FontRaster.TEXT,
						isChosen ? Palette.ON_STEEL : color);
			}
			return x;
		}

		/** Long words move closer together before the name of the option loses its end. */
		private float[] layout(Canvas canvas) {
			var choices = option.choices();
			int count = choices.size();
			var ends = new float[count + 1];
			for (int i = 0; i < count; i++) {
				ends[i + 1] = ends[i] + Math.round(canvas.width(option.label().apply(choices.get(i)), VALUE_SIZE, FontRaster.TEXT));
			}
			float room = right - left - canvas.width(option.name(), NAME_SIZE, FontRaster.TEXT) - 24 - ends[count];
			int padding = Math.clamp((int) room / count, MIN_PADDING, MAX_PADDING);
			float start = right - INSET - ends[count] - count * padding;
			for (int i = 0; i <= count; i++) {
				ends[i] += start + i * padding;
			}
			return ends;
		}

		/** @return null beside of them */
		private T choiceAt(double x) {
			for (int i = 0; i + 1 < edges.length; i++) {
				if (x >= edges[i] && x < edges[i + 1]) {
					return option.choices().get(i);
				}
			}
			return null;
		}

		@Override
		Effect effect(double mouseX) {
			var pointedAt = Minecraft.getInstance().getLastInputType().isKeyboard() ? null : choiceAt(mouseX);
			return option.about().effect().apply(pointedAt == null ? option.value() : pointedAt);
		}

		@Override
		public void onClick(double guiX, double guiY) {
			var pointedAt = choiceAt(Canvas.toUnits(guiX));
			if (pointedAt != null) {
				change(pointedAt);
			}
		}

		@Override
		public boolean keyPressed(int key, int scan, int modifiers) {
			int direction = isActivation(key) ? 1 : direction(key);
			if (direction == 0) {
				return false;
			}
			var choices = option.choices();
			change(choices.get(Math.floorMod(Option.indexOf(choices, option.value()) + direction, choices.size())));
			return true;
		}

		@Override
		String valueText() {
			return option.label().apply(option.value());
		}
	}

	/** For one of several rows of which exactly one is chosen. */
	private static final class RadioButton extends Pressable<String, Option.Entry> {
		private static final float DIAMETER = 20;

		private RadioButton(Option.Entry option, BiConsumer<Option<?>, Object> onChange) {
			super(option, onChange);
		}

		private boolean isChosen() {
			return option.id().equals(option.value());
		}

		@Override
		float drawControl(Canvas canvas, double mouseX, double mouseY) {
			float x = right - DIAMETER;
			float y = top + (HEIGHT - DIAMETER) / 2;
			boolean isChosen = isChosen();
			canvas.box(x, y, DIAMETER, DIAMETER, DIAMETER / 2, Palette.GROUND, isChosen ? Palette.STEEL : Palette.LINE_STRONG,
					isChosen ? 6 : 1);
			return drawState(canvas, option.state().get(), x);
		}

		@Override
		void press() {
			change(option.id());
		}

		@Override
		String valueText() {
			return CommonComponents.optionStatus(isChosen()).getString();
		}
	}

	/** For a row without a value that only does something. */
	private static final class PushButton extends Pressable<Boolean, Option.Action> {
		private PushButton(Option.Action option, BiConsumer<Option<?>, Object> onChange) {
			super(option, onChange);
		}

		@Override
		float drawControl(Canvas canvas, double mouseX, double mouseY) {
			var label = option.label().get();
			float boxWidth = Math.round(canvas.width(label, VALUE_SIZE, FontRaster.TEXT)) + 2 * GAP;
			float x = right - boxWidth;
			float y = top + (HEIGHT - BOX_HEIGHT) / 2;
			boolean isPointedAt = mouseX >= x && mouseX < right && mouseY >= y && mouseY < y + BOX_HEIGHT;
			canvas.box(x, y, boxWidth, BOX_HEIGHT, 6, isPointedAt ? Palette.RAISED : Palette.GROUND, Palette.LINE_STRONG, 1);
			canvas.centered(label, right - boxWidth / 2, y + 21, VALUE_SIZE, FontRaster.TEXT, Palette.TEXT);
			return drawState(canvas, option.state().get(), x);
		}

		/** Not a change that could be undone. */
		@Override
		void press() {
			option.change(true);
		}

		@Override
		String valueText() {
			return option.label().get();
		}
	}
}
