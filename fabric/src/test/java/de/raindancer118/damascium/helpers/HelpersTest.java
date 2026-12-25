package de.raindancer118.damascium.helpers;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import net.minecraft.SharedConstants;
import net.minecraft.server.Bootstrap;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

class HelpersTest {
	private static final long SECOND = 1_000_000_000;

	@BeforeAll
	static void start() {
		SharedConstants.tryDetectVersion();
		Bootstrap.bootStrap();
	}

	@Test
	void zoomArrivesNoMatterHowLongPicturesTake() {
		double one = Zoom.closer(1, 4, 0.05);
		double two = Zoom.closer(Zoom.closer(1, 4, 0.02), 4, 0.03);
		assertEquals(one, two, 1e-9);
		assertTrue(one > 1 && one < 4);
		assertEquals(4, Zoom.closer(3.99, 4, 1));
	}

	@Test
	void zoomMakesThingsLargerByItsFactor() {
		double angle = Zoom.narrower(70, 4);
		assertEquals(4, Math.tan(Math.toRadians(35)) / Math.tan(Math.toRadians(angle / 2)), 1e-9);
	}

	@Test
	void zoomHasLimits() {
		assertEquals(1.25, Zoom.changed(4, -100));
		assertEquals(60, Zoom.changed(4, 100));
	}

	@Test
	void timesAreShort() {
		assertEquals("0:07", Readouts.time(7));
		assertEquals("12:30", Readouts.time(750));
		assertEquals("2 h", Readouts.time(7300));
		assertEquals("9.5", Readouts.number(9.5F));
		assertEquals("10", Readouts.number(10));
	}

	@Test
	void theSameCountsTogetherUntilItIsGone() {
		var pickups = new Pickups();
		pickups.add(new ItemStack(Items.DIRT, 3), 3, 0);
		pickups.add(new ItemStack(Items.STONE), 1, SECOND);
		pickups.add(new ItemStack(Items.DIRT), 2, 2 * SECOND);
		var all = pickups.visible(3 * SECOND);
		assertEquals(2, all.size());
		assertEquals(5, all.getFirst().count);
		assertEquals(1, all.getFirst().strength(3 * SECOND));
		assertEquals(1, pickups.visible(6 * SECOND - 1).size());
		assertTrue(pickups.visible(7 * SECOND).isEmpty());
	}

	@Test
	void aFullRowIsNoSecondOne() {
		assertEquals(1, TooltipPictures.rows(9, 9));
		assertEquals(2, TooltipPictures.rows(10, 9));
	}
}
