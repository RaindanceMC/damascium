package de.raindancer118.damascium.ui;

import java.util.function.BiConsumer;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.AbstractWidget;
import net.minecraft.client.gui.narration.NarratedElementType;
import net.minecraft.client.gui.narration.NarrationElementOutput;
import net.minecraft.network.chat.Component;
import org.lwjgl.glfw.GLFW;

/** One setting with its control. */
abstract class Row<T, O extends Option<T>> extends AbstractWidget {
	/** Room for the control and the name next to it. */
	static final float HEIGHT = 44;
	private static final long SETTLING_NANOS = 500_000_000;
	final O option;
	private final BiConsumer<Option<?>, Object> changed;
	private boolean settling;
	private long changedAt;
	float left;
	float top;
	float right;
	/** Only what is inside of the list can be clicked. */
	float clipTop;
	float clipBottom;

	private Row(O option, BiConsumer<Option<?>, Object> changed) {
		super(0, 0, 0, 0, Component.literal(option.name()));
		this.option = option;
		this.changed = changed;
	}

	static Row<?, ?> of(Option<?> option, BiConsumer<Option<?>, Object> changed) {
		return switch (option) {
			case Option.Toggle toggle -> new Switch(toggle, changed);
			case Option.Range range -> new Slider(range, changed);
			case Option.Pick<?> pick -> new Choices<>(pick, changed);
			case Option.Entry entry -> new Chosen(entry, changed);
			case Option.Action action -> new Press(action, changed);
		};
	}

	float height() {
		return HEIGHT;
	}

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
		settle();
		changed.accept(option, before);
	}

	void settle() {
		settling = true;
		changedAt = System.nanoTime();
	}

	/** @return whether the last change may not have arrived in the picture yet */
	boolean isSettling() {
		if (settling) {
			var game = Minecraft.getInstance();
			if (game.level != null && !game.levelRenderer.hasRenderedAllSections()) {
				changedAt = System.nanoTime();
			}
			settling = System.nanoTime() - changedAt < SETTLING_NANOS;
		}
		return settling;
	}

	void draw(Canvas canvas, double mouseX, double mouseY) {
		if (isFocused() && Minecraft.getInstance().getLastInputType().isKeyboard()) {
			canvas.box(left - 12, top + 2, right - left + 24, height() - 4, 6, Palette.BLANK, Palette.STEEL, 2);
		}
		float room = control(canvas, mouseX, mouseY);
		canvas.text(canvas.fit(option.name(), room - left - 16, 15, FontRaster.TEXT), left, top + HEIGHT / 2 + 5, 15, FontRaster.TEXT,
				Palette.TEXT);
	}

	/** @return the left edge of the text, or that of the control if there is none */
	float beside(Canvas canvas, String state, float control) {
		if (state.isEmpty()) {
			return control;
		}
		canvas.rightAligned(state, control - 16, top + HEIGHT / 2 + 5, 14, FontRaster.TEXT, Palette.TEXT_SOFT);
		return control - 16 - canvas.width(state, 14, FontRaster.TEXT);
	}

	/** @return of the value below the mouse, or of the current one. null if it has none */
	Effect effect(double mouseX) {
		return option.about().effect().apply(option.value());
	}

	/** @return its left edge */
	abstract float control(Canvas canvas, double mouseX, double mouseY);

	@Override
	public boolean isMouseOver(double guiX, double guiY) {
		double x = Canvas.toUnits(guiX);
		double y = Canvas.toUnits(guiY);
		return x >= left - 12 && x < right + 12 && y >= Math.max(top, clipTop) && y < Math.min(top + height(), clipBottom);
	}

	@Override
	protected boolean clicked(double guiX, double guiY) {
		return isMouseOver(guiX, guiY);
	}

	@Override
	protected void renderWidget(GuiGraphics graphics, int mouseX, int mouseY, float partialTick) {}

	abstract String valueText();

	@Override
	protected void updateWidgetNarration(NarrationElementOutput output) {
		output.add(NarratedElementType.TITLE, Component.literal(option.name() + ": " + valueText()));
		var effect = option.about().effect().apply(option.value());
		output.add(NarratedElementType.HINT, Component.literal((effect == null ? "" : effect.spoken() + " ") + option.about().text()));
	}

	private static boolean activates(int key) {
		return key == GLFW.GLFW_KEY_ENTER || key == GLFW.GLFW_KEY_SPACE || key == GLFW.GLFW_KEY_KP_ENTER;
	}

	private static final class Switch extends Row<Boolean, Option.Toggle> {
		private Switch(Option.Toggle option, BiConsumer<Option<?>, Object> changed) {
			super(option, changed);
		}

		@Override
		float control(Canvas canvas, double mouseX, double mouseY) {
			boolean on = option.value();
			float x = right - 44;
			float y = top + (HEIGHT - 24) / 2;
			if (on) {
				canvas.box(x, y, 44, 24, 12, Palette.STEEL);
			} else {
				canvas.box(x, y, 44, 24, 12, Palette.GROUND, Palette.LINE_STRONG, 1);
			}
			canvas.box(on ? x + 23 : x + 3, y + 3, 18, 18, 9, on ? Palette.ON_STEEL : Palette.TEXT_SOFT);
			return beside(canvas, option.state().get(), x);
		}

		@Override
		public void onClick(double x, double y) {
			change(!option.value());
		}

		@Override
		public boolean keyPressed(int key, int scan, int modifiers) {
			if (activates(key)) {
				change(!option.value());
				return true;
			}
			return false;
		}

		@Override
		String valueText() {
			return net.minecraft.network.chat.CommonComponents.optionStatus(option.value()).getString();
		}
	}

	private static final class Slider extends Row<Integer, Option.Range> {
		private static final float TRACK = 180;
		private Integer held;

		private Slider(Option.Range option, BiConsumer<Option<?>, Object> changed) {
			super(option, changed);
		}

		private int shown() {
			return held != null ? held : option.value();
		}

		@Override
		boolean isSettling() {
			return held != null || super.isSettling();
		}

		@Override
		float control(Canvas canvas, double mouseX, double mouseY) {
			float x = right - TRACK;
			float middle = top + HEIGHT / 2;
			int range = Math.max(1, option.most() - option.least());
			float share = Math.clamp((shown() - option.least()) / (float) range, 0, 1);
			float knob = x + 8 + share * (TRACK - 16);
			canvas.box(x, middle - 2, TRACK, 4, 2, Palette.LINE);
			canvas.box(x, middle - 2, knob - x, 4, 2, Palette.STEEL);
			canvas.box(knob - 8, middle - 8, 16, 16, 8, Palette.STEEL, Palette.GROUND, 2);
			var label = option.label().apply(shown());
			canvas.rightAligned(label, x - 16, middle + 5, 14, FontRaster.TEXT, Palette.TEXT_SOFT);
			return x - 16 - canvas.width(label, 14, FontRaster.TEXT);
		}

		@Override
		Effect effect(double mouseX) {
			return option.about().effect().apply(shown());
		}

		private void grab(double guiX) {
			double share = (Canvas.toUnits(guiX) - (right - TRACK + 8)) / (TRACK - 16);
			int steps = (int) Math.round(share * (option.most() - option.least()) / option.step());
			int value = Math.clamp((long) option.least() + (long) steps * option.step(), option.least(), option.most());
			if (option.late()) {
				held = value;
			} else {
				change(value);
			}
		}

		@Override
		public void onClick(double x, double y) {
			if (Canvas.toUnits(x) >= right - TRACK - 8) {
				grab(x);
			}
		}

		@Override
		protected void onDrag(double x, double y, double dragX, double dragY) {
			grab(x);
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
			int way = key == GLFW.GLFW_KEY_RIGHT ? 1 : key == GLFW.GLFW_KEY_LEFT ? -1 : 0;
			if (way == 0) {
				return false;
			}
			change(Math.clamp((long) option.value() + (long) way * option.step(), option.least(), option.most()));
			return true;
		}

		@Override
		String valueText() {
			return option.label().apply(shown());
		}
	}

	private static final class Choices<T> extends Row<T, Option.Pick<T>> {
		private float[] edges = {};

		private Choices(Option.Pick<T> option, BiConsumer<Option<?>, Object> changed) {
			super(option, changed);
		}

		@Override
		float control(Canvas canvas, double mouseX, double mouseY) {
			var choices = option.choices();
			edges = new float[choices.size() + 1];
			for (int i = 0; i < choices.size(); i++) {
				edges[i + 1] = edges[i] + Math.round(canvas.width(option.label().apply(choices.get(i)), 14, FontRaster.TEXT));
			}
			// Long words move closer together before the name loses its end
			float room = right - left - canvas.width(option.name(), 15, FontRaster.TEXT) - 24 - edges[choices.size()];
			int around = Math.clamp((int) room / choices.size(), 12, 24);
			for (int i = 1; i < edges.length; i++) {
				edges[i] += i * around;
			}
			float x = right - edges[choices.size()] - 4;
			float y = top + (HEIGHT - 32) / 2;
			canvas.box(x, y, edges[choices.size()] + 4, 32, 6, Palette.RAISED);
			for (int i = 0; i < choices.size(); i++) {
				edges[i] += x + 2;
			}
			edges[choices.size()] += x + 2;
			var value = option.value();
			for (int i = 0; i < choices.size(); i++) {
				boolean chosen = choices.get(i).equals(value);
				boolean over = mouseX >= edges[i] && mouseX < edges[i + 1] && mouseY >= y && mouseY < y + 32;
				if (chosen) {
					canvas.box(edges[i], y + 2, edges[i + 1] - edges[i], 28, 4, Palette.STEEL);
				}
				canvas.centered(option.label().apply(choices.get(i)), (edges[i] + edges[i + 1]) / 2, y + 21, 14, FontRaster.TEXT,
						chosen ? Palette.ON_STEEL : over ? Palette.TEXT : Palette.TEXT_SOFT);
			}
			return x;
		}

		/** @return null beside of them */
		private T at(double x) {
			for (int i = 0; i + 1 < edges.length; i++) {
				if (x >= edges[i] && x < edges[i + 1]) {
					return option.choices().get(i);
				}
			}
			return null;
		}

		@Override
		Effect effect(double mouseX) {
			var pointed = Minecraft.getInstance().getLastInputType().isKeyboard() ? null : at(mouseX);
			return option.about().effect().apply(pointed == null ? option.value() : pointed);
		}

		@Override
		public void onClick(double guiX, double guiY) {
			var pointed = at(Canvas.toUnits(guiX));
			if (pointed != null) {
				change(pointed);
			}
		}

		@Override
		public boolean keyPressed(int key, int scan, int modifiers) {
			int way = key == GLFW.GLFW_KEY_RIGHT || activates(key) ? 1 : key == GLFW.GLFW_KEY_LEFT ? -1 : 0;
			if (way == 0) {
				return false;
			}
			var choices = option.choices();
			change(choices.get(Math.floorMod(choices.indexOf(option.value()) + way, choices.size())));
			return true;
		}

		@Override
		String valueText() {
			return option.label().apply(option.value());
		}
	}

	private static final class Chosen extends Row<String, Option.Entry> {
		private Chosen(Option.Entry option, BiConsumer<Option<?>, Object> changed) {
			super(option, changed);
		}

		private boolean isChosen() {
			return option.id().equals(option.value());
		}

		@Override
		float control(Canvas canvas, double mouseX, double mouseY) {
			float x = right - 20;
			float y = top + (HEIGHT - 20) / 2;
			boolean chosen = isChosen();
			canvas.box(x, y, 20, 20, 10, Palette.GROUND, chosen ? Palette.STEEL : Palette.LINE_STRONG, chosen ? 6 : 1);
			return beside(canvas, option.state().get(), x);
		}

		@Override
		public void onClick(double x, double y) {
			change(option.id());
		}

		@Override
		public boolean keyPressed(int key, int scan, int modifiers) {
			if (activates(key)) {
				change(option.id());
				return true;
			}
			return false;
		}

		@Override
		String valueText() {
			return net.minecraft.network.chat.CommonComponents.optionStatus(isChosen()).getString();
		}
	}

	private static final class Press extends Row<Boolean, Option.Action> {
		private Press(Option.Action option, BiConsumer<Option<?>, Object> changed) {
			super(option, changed);
		}

		@Override
		float control(Canvas canvas, double mouseX, double mouseY) {
			float w = Math.round(canvas.width(option.label(), 14, FontRaster.TEXT)) + 32;
			float y = top + (HEIGHT - 32) / 2;
			boolean over = mouseX >= right - w && mouseX < right && mouseY >= y && mouseY < y + 32;
			canvas.box(right - w, y, w, 32, 6, over ? Palette.RAISED : Palette.GROUND, Palette.LINE_STRONG, 1);
			canvas.centered(option.label(), right - w / 2, y + 21, 14, FontRaster.TEXT, Palette.TEXT);
			return right - w;
		}

		@Override
		public void onClick(double x, double y) {
			option.change(true);
		}

		@Override
		public boolean keyPressed(int key, int scan, int modifiers) {
			if (activates(key)) {
				option.change(true);
				return true;
			}
			return false;
		}

		@Override
		String valueText() {
			return option.label();
		}
	}
}
