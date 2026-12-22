package de.raindancer118.damascium.ui;

import java.util.function.BiConsumer;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.AbstractWidget;
import net.minecraft.client.gui.narration.NarratedElementType;
import net.minecraft.client.gui.narration.NarrationElementOutput;
import net.minecraft.network.chat.Component;
import org.lwjgl.glfw.GLFW;

/** One setting with its control. The control stays in embers until the change has arrived in the picture. */
abstract class Row<T, O extends Option<T>> extends AbstractWidget {
	/** Room for the control and the name next to it. */
	static final float HEIGHT = 44;
	private static final float EXPLANATION = 18;
	final O option;
	private final BiConsumer<Option<?>, Object> changed;
	private final Heat heat = new Heat();
	private boolean settling;
	/** Shows the first sentence about the option below its name at all times. */
	boolean explained;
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
		return explained ? HEIGHT + EXPLANATION : HEIGHT;
	}

	/** What an option does is told in its first sentence. */
	static String firstSentence(String text) {
		int end = text.indexOf(". ");
		return end < 0 ? text : text.substring(0, end + 1);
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
		glow();
		changed.accept(option, before);
	}

	void glow() {
		heat.strike();
		settling = true;
	}

	/** Chunks being rebuilt keep it hot. */
	float heat() {
		if (settling) {
			var game = Minecraft.getInstance();
			if (game.level != null && !game.levelRenderer.hasRenderedAllSections()) {
				heat.strike();
			} else if (heat.now() < 0.5F) {
				settling = false;
			}
		}
		return heat.now();
	}

	int ember(int cold) {
		return Look.mix(cold, Look.EMBER, heat());
	}

	void draw(Canvas canvas, double mouseX, double mouseY) {
		if (isFocused() && Minecraft.getInstance().getLastInputType().isKeyboard()) {
			canvas.box(left - 12, top + 2, right - left + 24, height() - 4, 6, Look.BLANK, Look.STEEL, 2);
		}
		float room = control(canvas, mouseX, mouseY);
		canvas.text(canvas.fit(option.name(), room - left - 16, 15, Type.TEXT), left, top + HEIGHT / 2 + 5, 15, Type.TEXT, Look.TEXT);
		if (explained) {
			canvas.text(canvas.fit(firstSentence(option.info()), right - left, 13, Type.TEXT), left, top + HEIGHT + 3, 13, Type.TEXT, Look.TEXT_FAINT);
		}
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
	protected void renderWidget(GuiGraphics graphics, int mouseX, int mouseY, float partialTick) {
	}

	abstract String valueText();

	@Override
	protected void updateWidgetNarration(NarrationElementOutput output) {
		output.add(NarratedElementType.TITLE, Component.literal(option.name() + ": " + valueText()));
		output.add(NarratedElementType.HINT, Component.literal(option.info()));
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
				canvas.box(x, y, 44, 24, 12, ember(Look.STEEL));
			} else {
				canvas.box(x, y, 44, 24, 12, Look.GROUND, ember(Look.LINE_STRONG), 1);
			}
			canvas.box(on ? x + 23 : x + 3, y + 3, 18, 18, 9, on ? Look.ON_STEEL : ember(Look.TEXT_SOFT));
			return x;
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
		float heat() {
			return held != null ? 1 : super.heat();
		}

		@Override
		float control(Canvas canvas, double mouseX, double mouseY) {
			float x = right - TRACK;
			float middle = top + HEIGHT / 2;
			int range = Math.max(1, option.most() - option.least());
			float share = Math.clamp((shown() - option.least()) / (float) range, 0, 1);
			float knob = x + 8 + share * (TRACK - 16);
			int color = ember(Look.STEEL);
			canvas.box(x, middle - 2, TRACK, 4, 2, Look.LINE);
			canvas.box(x, middle - 2, knob - x, 4, 2, color);
			canvas.box(knob - 8, middle - 8, 16, 16, 8, color, Look.GROUND, 2);
			var label = option.label().apply(shown());
			canvas.rightAligned(label, x - 16, middle + 5, 14, Type.TEXT, Look.TEXT_SOFT);
			return x - 16 - canvas.width(label, 14, Type.TEXT);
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
				edges[i + 1] = edges[i] + Math.round(canvas.width(option.label().apply(choices.get(i)), 14, Type.TEXT)) + 24;
			}
			float x = right - edges[choices.size()] - 4;
			float y = top + (HEIGHT - 32) / 2;
			canvas.box(x, y, edges[choices.size()] + 4, 32, 6, Look.RAISED);
			for (int i = 0; i < choices.size(); i++) {
				edges[i] += x + 2;
			}
			edges[choices.size()] += x + 2;
			var value = option.value();
			for (int i = 0; i < choices.size(); i++) {
				boolean chosen = choices.get(i).equals(value);
				boolean over = mouseX >= edges[i] && mouseX < edges[i + 1] && mouseY >= y && mouseY < y + 32;
				if (chosen) {
					canvas.box(edges[i], y + 2, edges[i + 1] - edges[i], 28, 4, ember(Look.STEEL));
				}
				canvas.centered(option.label().apply(choices.get(i)), (edges[i] + edges[i + 1]) / 2, y + 21, 14, Type.TEXT,
					chosen ? Look.ON_STEEL : over ? Look.TEXT : Look.TEXT_SOFT);
			}
			return x;
		}

		@Override
		public void onClick(double guiX, double guiY) {
			double x = Canvas.toUnits(guiX);
			for (int i = 0; i + 1 < edges.length; i++) {
				if (x >= edges[i] && x < edges[i + 1]) {
					change(option.choices().get(i));
				}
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
			canvas.box(x, y, 20, 20, 10, Look.GROUND, chosen ? ember(Look.STEEL) : Look.LINE_STRONG, chosen ? 6 : 1);
			return x;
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
			float w = Math.round(canvas.width(option.label(), 14, Type.TEXT)) + 32;
			float y = top + (HEIGHT - 32) / 2;
			boolean over = mouseX >= right - w && mouseX < right && mouseY >= y && mouseY < y + 32;
			canvas.box(right - w, y, w, 32, 6, over ? Look.RAISED : Look.GROUND, Look.LINE_STRONG, 1);
			canvas.centered(option.label(), right - w / 2, y + 21, 14, Type.TEXT, Look.TEXT);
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
