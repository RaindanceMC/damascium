package de.raindancer118.damascium.helpers;

import de.raindancer118.damascium.Settings;
import java.util.List;
import java.util.Optional;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.GuiPipeline;
import net.minecraft.client.gui.screens.inventory.tooltip.ClientTooltipComponent;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.state.MapRenderState;
import net.minecraft.core.component.DataComponents;
import net.minecraft.resources.Identifier;
import net.minecraft.world.inventory.tooltip.TooltipComponent;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.component.TooltipDisplay;
import net.minecraft.world.level.saveddata.maps.MapId;

/** Shows in the tooltip of an item what is in it, or what it does: the things in a shulker box, a map, how much food fills. */
public final class TooltipPictures {
	private static final int SLOT = 18;
	private static final int COLUMNS = 9;
	private static final int MAP_SIZE = 72;
	private static final int MAP_PIXELS = 128;
	private static final int ICON = 9;
	/** Nobody can eat more than that. */
	private static final int FULL_STOMACH = 20;
	private static final int SHADE_COLOR = 0x30FFFFFF;
	private static final int SATURATION_COLOR = 0xFFE0B040;
	private static final Identifier FULL = Identifier.withDefaultNamespace("hud/food_full");
	private static final Identifier HALF = Identifier.withDefaultNamespace("hud/food_half");

	/** What Minecraft carries from the item to the tooltip. */
	private record Box(List<ItemStack> items) implements TooltipComponent {}

	private record Map(MapId id) implements TooltipComponent {}

	private record Food(int nutrition, float saturation) implements TooltipComponent {}

	private TooltipPictures() {}

	/** @return what to show for an item that has no picture of its own */
	public static Optional<TooltipComponent> of(ItemStack stack) {
		return Settings.get().tooltipPictures ? pictureOf(stack) : Optional.empty();
	}

	static Optional<TooltipComponent> pictureOf(ItemStack stack) {
		if (stack.getOrDefault(DataComponents.TOOLTIP_DISPLAY, TooltipDisplay.DEFAULT).hideTooltip()) {
			return Optional.empty();
		}
		var contents = stack.get(DataComponents.CONTAINER);
		if (contents != null) {
			var items = contents.nonEmptyItemCopyStream().toList();
			return items.isEmpty() ? Optional.empty() : Optional.of(new Box(items));
		}
		var map = stack.get(DataComponents.MAP_ID);
		if (map != null) {
			return Optional.of(new Map(map));
		}
		var food = stack.get(DataComponents.FOOD);
		return food == null ? Optional.empty() : Optional.of(new Food(Math.min(food.nutrition(), FULL_STOMACH), food.saturation()));
	}

	/** @return null for what Minecraft or another mod knows */
	public static ClientTooltipComponent draw(TooltipComponent what) {
		return switch (what) {
			case Box box -> new BoxPicture(box.items);
			case Map map -> new MapPicture(map.id);
			case Food food -> new FoodPicture(food);
			default -> null;
		};
	}

	/** @return how many rows a number of things needs */
	static int rows(int things, int columns) {
		return (things + columns - 1) / columns;
	}

	private record BoxPicture(List<ItemStack> items) implements ClientTooltipComponent {
		@Override
		public int getHeight(Font font) {
			return rows(items.size(), COLUMNS) * SLOT + 3;
		}

		@Override
		public int getWidth(Font font) {
			return Math.min(items.size(), COLUMNS) * SLOT;
		}

		@Override
		public void extractImage(Font font, int x, int y, int width, int height, GuiGraphicsExtractor graphics) {
			for (int i = 0; i < items.size(); i++) {
				int left = x + i % COLUMNS * SLOT;
				int top = y + i / COLUMNS * SLOT;
				graphics.fill(left, top, left + SLOT - 1, top + SLOT - 1, SHADE_COLOR);
				graphics.item(items.get(i), left + 1, top + 1);
				graphics.itemDecorations(font, items.get(i), left + 1, top + 1);
			}
		}
	}

	private record MapPicture(MapId id) implements ClientTooltipComponent {
		@Override
		public int getHeight(Font font) {
			return Minecraft.getInstance().level.getMapData(id) == null ? 0 : MAP_SIZE + 3;
		}

		@Override
		public int getWidth(Font font) {
			return getHeight(font) == 0 ? 0 : MAP_SIZE;
		}

		@Override
		public void extractImage(Font font, int x, int y, int width, int height, GuiGraphicsExtractor graphics) {
			var game = Minecraft.getInstance();
			var data = game.level.getMapData(id);
			if (data == null) {
				return;
			}
			var state = new MapRenderState();
			game.getMapRenderer().extractRenderState(id, data, state);
			graphics.pose().pushMatrix();
			graphics.pose().translate(x, y);
			graphics.pose().scale((float) MAP_SIZE / MAP_PIXELS);
			graphics.map(state);
			graphics.pose().popMatrix();
		}
	}

	private record FoodPicture(Food food) implements ClientTooltipComponent {
		@Override
		public int getHeight(Font font) {
			return ICON + 4;
		}

		@Override
		public int getWidth(Font font) {
			return rows(food.nutrition(), 2) * ICON;
		}

		@Override
		public void extractImage(Font font, int x, int y, int width, int height, GuiGraphicsExtractor graphics) {
			int icons = rows(food.nutrition(), 2);
			for (int i = 0; i < icons; i++) {
				graphics.blitSprite(GuiPipeline.TEXTURED, 2 * i + 1 == food.nutrition() ? HALF : FULL, x + i * ICON, y, ICON, ICON);
			}
			// The line below lasts as long as the food keeps one going
			graphics.fill(x, y + ICON, x + Math.round(Math.min(food.saturation(), FULL_STOMACH) / 2 * ICON), y + ICON + 1,
					SATURATION_COLOR);
		}
	}
}
