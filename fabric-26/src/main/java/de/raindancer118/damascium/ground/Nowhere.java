package de.raindancer118.damascium.ground;

import de.raindancer118.damascium.ForeignMixins;
import java.io.Serializable;
import java.lang.reflect.InvocationHandler;
import java.lang.reflect.Method;
import java.lang.reflect.Proxy;
import java.util.Map;
import java.util.function.BiFunction;
import java.util.function.Function;
import java.util.function.Predicate;
import net.minecraft.core.BlockPos;
import net.minecraft.world.level.WorldGenLevel;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.material.FluidState;
import net.minecraft.world.level.material.Fluids;

/**
 * A world with nothing in it, for trees that grow in {@link GuessedTrees}. They want a whole one but only ask which blocks there are.
 * Everything else throws.
 */
final class Nowhere {
	/** Only there to get the name of a method, which is not the same in development and in the game. */
	private interface Question extends BiFunction<WorldGenLevel, BlockPos, Object>, Serializable {}

	/** Likewise. */
	private interface Check<T> extends Serializable {
		boolean isTrue(WorldGenLevel world, BlockPos pos, Predicate<T> check);
	}

	/** By the names of the methods, from what they are called with. */
	private static final Map<String, Function<Object[], Object>> ANSWERS = Map.of(
			name(WorldGenLevel::getBlockState), about -> Blocks.AIR.defaultBlockState(),
			name(WorldGenLevel::getFluidState), about -> Fluids.EMPTY.defaultFluidState(),
			ForeignMixins.name((Check<BlockState>) WorldGenLevel::isStateAtPosition),
			about -> test(about[1], Blocks.AIR.defaultBlockState()),
			ForeignMixins.name((Check<FluidState>) WorldGenLevel::isFluidAtPosition),
			about -> test(about[1], Fluids.EMPTY.defaultFluidState()));
	private static final String GET_BLOCK_ENTITY = name(WorldGenLevel::getBlockEntity);
	static final WorldGenLevel INSTANCE = (WorldGenLevel) Proxy.newProxyInstance(Nowhere.class.getClassLoader(),
			new Class<?>[] {WorldGenLevel.class}, Nowhere::answer);

	private Nowhere() {}

	private static String name(Question question) {
		return ForeignMixins.name(question);
	}

	@SuppressWarnings("unchecked")
	private static boolean test(Object check, Object block) {
		return ((Predicate<Object>) check).test(block);
	}

	private static Object answer(Object world, Method question, Object[] about) throws Throwable {
		var answer = ANSWERS.get(question.getName());
		if (answer != null) {
			return answer.apply(about);
		}
		if (question.getName().equals(GET_BLOCK_ENTITY)) {
			return null;
		}
		if (!question.isDefault()) {
			throw new UnsupportedOperationException(question + " of a world that does not exist");
		}
		return InvocationHandler.invokeDefault(world, question, about);
	}
}
