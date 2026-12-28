package de.raindancer118.damascium.engine;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import de.raindancer118.damascium.Game;
import de.raindancer118.damascium.Merged;
import java.io.IOException;
import java.lang.reflect.Proxy;
import java.util.HashSet;
import java.util.Set;
import net.minecraft.SharedConstants;
import net.minecraft.core.BlockPos;
import net.minecraft.server.Bootstrap;
import net.minecraft.world.level.BlockAndLightGetter;
import net.minecraft.world.level.block.Blocks;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/** A torch in the hand of a player lights the blocks around, if a mod for that is there. */
class ExtraLightTest {
	private static class Adds {
		private static void handler$dynamicLight(BlockAndLightGetter level, BlockPos pos, CallbackInfoReturnable<Integer> cir) {}
	}

	private static class Harmless {
		private void handler$weather(CallbackInfo ci) {}
	}

	@BeforeAll
	static void start() {
		SharedConstants.tryDetectVersion();
		Bootstrap.bootStrap();
	}

	@Test
	void seesWhoElseMakesLight() throws IOException {
		assertTrue(Region.isLitByOthers(Merged.of(Adds.class)));
		assertFalse(Region.isLitByOthers(Merged.of(Harmless.class)));
		assertFalse(Game.LIGHT.stream().anyMatch(Region::isLitByOthers));
	}

	/** A mod can build something into any class that the number comes through. */
	@Test
	void looksAtEveryClassThatLightComesThrough() {
		var through = new HashSet<Class<?>>();
		var level = (BlockAndLightGetter) Proxy.newProxyInstance(getClass().getClassLoader(), new Class<?>[] {BlockAndLightGetter.class},
				(self, method, arguments) -> {
					StackWalker.getInstance(StackWalker.Option.RETAIN_CLASS_REFERENCE).walk(frames -> {
						frames.map(StackWalker.StackFrame::getDeclaringClass).takeWhile(type -> type != Game.class)
								.filter(type -> type.getName().startsWith("net.minecraft.")).forEach(through::add);
						return null;
					});
					return 7;
				});
		assertEquals(7 << 20 | 7 << 4, Game.light(level, Blocks.STONE.defaultBlockState(), BlockPos.ZERO));
		assertEquals(Set.copyOf(Game.LIGHT), through);
	}
}
