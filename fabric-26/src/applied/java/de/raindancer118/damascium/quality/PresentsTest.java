package de.raindancer118.damascium.quality;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import de.raindancer118.damascium.Settings;
import net.minecraft.client.renderer.block.model.properties.conditional.IsXmas;
import net.minecraft.client.renderer.blockentity.ChestRenderer;
import org.junit.jupiter.api.Test;

/** Chests in minecarts follow the same setting as those that stand somewhere, see {@link DetailTest}. */
class PresentsTest {
	@Test
	void chestsInMinecarts() {
		var chests = new IsXmas();
		assertEquals(ChestRenderer.xmasTextures(), chests.get(null));
		Settings.get().christmasChests = 1;
		assertTrue(chests.get(null));
		Settings.get().christmasChests = 2;
		assertFalse(chests.get(null));
	}
}
