package de.raindancer118.damascium.engine;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import de.raindancer118.damascium.Merged;
import java.io.IOException;
import net.minecraft.client.renderer.LevelRenderer;
import net.minecraft.core.BlockPos;
import net.minecraft.world.level.BlockAndTintGetter;
import net.minecraft.world.level.LightLayer;
import net.minecraft.world.level.block.state.BlockState;
import org.junit.jupiter.api.Test;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/** A torch in the hand of a player lights the blocks around, if a mod for that is there. */
class ExtraLightTest {
	private static class Adds {
		private static void handler$dynamicLight(BlockAndTintGetter level, BlockState state, BlockPos pos, CallbackInfoReturnable<Integer> cir) {
		}
	}

	private static class Replaces {
		private static int redirect$dynamicLight(BlockAndTintGetter level, LightLayer layer, BlockPos pos) {
			return 15;
		}
	}

	private static class Harmless {
		private void handler$weather(CallbackInfo ci) {
		}
	}

	@Test
	void seesWhoElseMakesLight() throws IOException {
		assertTrue(Region.isLitByOthers(Merged.of(Adds.class)));
		assertTrue(Region.isLitByOthers(Merged.of(Replaces.class)));
		assertFalse(Region.isLitByOthers(Merged.of(Harmless.class)));
		assertFalse(Region.isLitByOthers(LevelRenderer.class));
	}
}
