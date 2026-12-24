package de.raindancer118.damascium.platform;

import static org.junit.jupiter.api.Assertions.assertDoesNotThrow;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import net.minecraft.core.Direction;
import net.minecraft.world.level.block.HalfTransparentBlock;
import net.minecraft.world.level.block.LiquidBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.material.FluidState;
import org.junit.jupiter.api.Test;

class AdditionsTest {
	interface Offer {
		default boolean hides() {
			return false;
		}
	}

	static class Usual implements Offer {}

	static class Special extends Usual {
		@Override
		public boolean hides() {
			return true;
		}
	}

	@Test
	void onlyWhoDoesSomethingElseIsSpecial() {
		assertFalse(Additions.overrides("hides").get(Usual.class));
		assertTrue(Additions.overrides("hides").get(Special.class));
	}

	/**
	 * NeoForge 21.0 and the first builds of 21.1 did not ask blocks whether they hide a liquid. No section with water could be built there.
	 */
	@Test
	void nobodyDoesSomethingElseThanAnOlderNeoForgeOffers() {
		assertFalse(Additions.overrides("shouldHideAdjacentFluidFaceSomeDay", BlockState.class, Direction.class, FluidState.class)
				.get(LiquidBlock.class));
		assertDoesNotThrow(() -> Additions.overrides("shouldHideAdjacentFluidFace", BlockState.class, Direction.class, FluidState.class)
				.get(HalfTransparentBlock.class));
	}
}
