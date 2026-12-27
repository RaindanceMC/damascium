package de.raindancer118.damascium.engine;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;

import de.raindancer118.damascium.platform.Additions;
import net.minecraft.SharedConstants;
import net.minecraft.server.Bootstrap;
import net.minecraft.world.level.block.BambooStalkBlock;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.RenderShape;
import net.minecraft.world.level.block.state.properties.BambooLeaves;
import org.junit.jupiter.api.Test;

class AdditionsTest {
	/** Otherwise they would look right, but take the long way through NeoForge's builder. */
	@Test
	void minecraftsBlocksAreUsual() throws Exception {
		SharedConstants.tryDetectVersion();
		Bootstrap.bootStrap();
		var models = Looks.load(true);
		for (var state : Block.BLOCK_STATE_REGISTRY) {
			// NeoForge gives stalk and leaves of bamboo different light, Minecraft only looks at the first of the two
			boolean isBamboo = state.is(Blocks.BAMBOO) && state.getValue(BambooStalkBlock.LEAVES) != BambooLeaves.NONE;
			assertEquals(isBamboo, state.getRenderShape() == RenderShape.MODEL && Additions.drawsItself(state, models.model(state)),
					state::toString);
			assertFalse(!state.getFluidState().isEmpty() && Additions.drawsItself(state, models.fluids()), state::toString);
			assertFalse(Additions.hidesNeighbours(state), state::toString);
			assertFalse(Additions.glowsByPlace(state), state::toString);
		}
	}
}
