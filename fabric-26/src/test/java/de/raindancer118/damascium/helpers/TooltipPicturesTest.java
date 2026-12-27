package de.raindancer118.damascium.helpers;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import de.raindancer118.damascium.Components;
import java.util.LinkedHashSet;
import java.util.List;
import net.minecraft.core.component.DataComponents;
import net.minecraft.server.Bootstrap;
import net.minecraft.SharedConstants;
import net.minecraft.world.food.FoodProperties;
import net.minecraft.world.item.component.ItemContainerContents;
import net.minecraft.world.item.component.TooltipDisplay;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.ItemStack;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

class TooltipPicturesTest {
	@BeforeAll
	static void start() {
		SharedConstants.tryDetectVersion();
		Bootstrap.bootStrap();
		Components.bind();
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
		var box = box();
		box.set(DataComponents.TOOLTIP_DISPLAY, new TooltipDisplay(false, true, new LinkedHashSet<>()));
		assertTrue(TooltipPictures.pictureOf(box).isEmpty());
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
