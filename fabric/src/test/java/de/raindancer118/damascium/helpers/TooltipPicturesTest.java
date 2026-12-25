package de.raindancer118.damascium.helpers;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.List;
import net.minecraft.SharedConstants;
import net.minecraft.core.component.DataComponentType;
import net.minecraft.core.component.DataComponents;
import net.minecraft.server.Bootstrap;
import net.minecraft.util.Unit;
import net.minecraft.world.food.FoodProperties;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.component.ItemContainerContents;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

class TooltipPicturesTest {
	@BeforeAll
	static void start() {
		SharedConstants.tryDetectVersion();
		Bootstrap.bootStrap();
	}

	private static ItemStack box() {
		var box = new ItemStack(Items.SHULKER_BOX);
		box.set(DataComponents.CONTAINER, ItemContainerContents.fromItems(List.of(new ItemStack(Items.DIAMOND))));
		return box;
	}

	/** Servers do that with the buttons of their menus. */
	@Test
	void whatIsHiddenStaysHidden() {
		assertTrue(TooltipPictures.pictureOf(box()).isPresent());
		for (DataComponentType<Unit> hidden : List.of(DataComponents.HIDE_TOOLTIP, DataComponents.HIDE_ADDITIONAL_TOOLTIP)) {
			var box = box();
			box.set(hidden, Unit.INSTANCE);
			assertTrue(TooltipPictures.pictureOf(box).isEmpty(), hidden.toString());
		}
	}

	/** A server can say any number, and each picture is drawn on its own. */
	@Test
	void noFoodFillsMoreThanEverything() {
		assertEquals(27, widthFor(5));
		assertEquals(90, widthFor(20));
		assertEquals(90, widthFor(2_000_000_000));
		assertEquals(90, widthFor(Integer.MAX_VALUE));
	}

	private static int widthFor(int nutrition) {
		var food = new ItemStack(Items.BREAD);
		food.set(DataComponents.FOOD, new FoodProperties.Builder().nutrition(nutrition).saturationModifier(1).build());
		return TooltipPictures.draw(TooltipPictures.pictureOf(food).orElseThrow()).getWidth(null);
	}
}
