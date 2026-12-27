package de.raindancer118.damascium.ground;

import java.util.function.Predicate;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.levelgen.SurfaceRules.ConditionSource;
import net.minecraft.world.level.levelgen.SurfaceRules.RuleSource;
import net.minecraft.world.level.levelgen.SurfaceRules;
import net.minecraft.world.level.levelgen.WorldGenerationContext;

/**
 * What the rules for the surface make of stone at each height below the surface, wherever that does not depend on the blocks around it. So
 * whole layers can be answered at once. Theorem 7 of docs/proof/ground.md.
 */
final class BelowSurface {
	/** What a part of the rules says about a height. */
	private enum Answer {
		/** For a condition: true. */
		YES,
		/** For a condition: false. For a rule: the stone stays what it is. */
		NO,
		/** Only the position decides, so each block has to be asked for. */
		VARIES,
		/** Nobody knows without looking at the block and what is above it. */
		DEPENDS
	}

	/** From this height on upwards the surroundings matter. */
	final int end;
	/** Whether they already matter at the surface level of a column, if that is lower than {@link #end}. */
	final boolean endsAtSurface;
	private final WorldGenerationContext world;
	private final int bottom;
	private final Predicate<ConditionSource> neverHold;
	/** An {@link Answer} or a {@link BlockState} for each height below the end. */
	private final Object[] answers;
	private boolean asksForSurface;

	/**
	 * @param top the first height above all blocks
	 * @param neverHold conditions that are known to be false for the whole chunk
	 */
	BelowSurface(RuleSource rules, WorldGenerationContext world, BlockState stone, int bottom, int top, Predicate<ConditionSource> neverHold) {
		this.world = world;
		this.bottom = bottom;
		this.neverHold = neverHold;
		answers = new Object[Math.max(top - bottom, 0)];
		int y = bottom;
		for (; y < top; y++) {
			var answer = evaluate(rules, y);
			if (answer == Answer.DEPENDS) {
				break;
			}
			answers[y - bottom] = simplify(answer, stone);
		}
		end = y;
		endsAtSurface = asksForSurface;
	}

	private static Object simplify(Object answer, BlockState stone) {
		if (answer == stone) {
			return Answer.NO;
		}
		return answer instanceof BlockState state && !isSolid(state) ? Answer.VARIES : answer;
	}

	/** @return true if heights, light, water and random ticks do not notice when one such block takes the place of another */
	static boolean isSolid(BlockState state) {
		return !state.isAir() && state.blocksMotion() && state.getFluidState().isEmpty() && !state.isRandomlyTicking();
	}

	/** @return what stone at this height turns into, or null if it stays or if that is not the same everywhere */
	BlockState replacement(int y) {
		return answers[y - bottom] instanceof BlockState state ? state : null;
	}

	/** @return whether every single stone at this height has to be asked for */
	boolean varies(int y) {
		return answers[y - bottom] == Answer.VARIES;
	}

	/** @return an {@link Answer} or a {@link BlockState} */
	private Object evaluate(RuleSource rule, int y) {
		return switch (rule) {
			case SurfaceRules.BlockRuleSource block -> block.rule().state();
			case SurfaceRules.Bandlands bands -> Answer.VARIES;
			case SurfaceRules.TestRuleSource test -> {
				var condition = evaluate(test.ifTrue(), y);
				if (condition == Answer.NO) {
					yield Answer.NO;
				}
				var then = evaluate(test.thenRun(), y);
				yield condition == Answer.YES || then == Answer.NO || then == Answer.DEPENDS ? then : condition;
			}
			case SurfaceRules.SequenceRuleSource sequence -> evaluateSequence(sequence, y);
			default -> Answer.DEPENDS;
		};
	}

	/** The first rule that says something wins, unless one before it may say something at some positions. */
	private Object evaluateSequence(SurfaceRules.SequenceRuleSource sequence, int y) {
		var before = Answer.NO;
		for (var rule : sequence.sequence()) {
			var answer = evaluate(rule, y);
			if (answer == Answer.DEPENDS) {
				return answer;
			}
			if (answer == Answer.VARIES) {
				before = Answer.VARIES;
			} else if (answer != Answer.NO) {
				return before == Answer.VARIES ? before : answer;
			}
		}
		return before;
	}

	private Answer evaluate(ConditionSource condition, int y) {
		if (neverHold.test(condition)) {
			return Answer.NO;
		}
		return switch (condition) {
			case SurfaceRules.AbovePreliminarySurface surface -> {
				asksForSurface = true;
				yield Answer.NO;
			}
			case SurfaceRules.VerticalGradientConditionSource gradient -> {
				if (y <= gradient.trueAtAndBelow().resolveY(world)) {
					yield Answer.YES;
				}
				yield y >= gradient.falseAtAndAbove().resolveY(world) ? Answer.NO : Answer.VARIES;
			}
			case SurfaceRules.YConditionSource height when !height.addStoneDepth() && height.surfaceDepthMultiplier() == 0 ->
				y >= height.anchor().resolveY(world) ? Answer.YES : Answer.NO;
			case SurfaceRules.NotConditionSource not -> switch (evaluate(not.target(), y)) {
				case YES -> Answer.NO;
				case NO -> Answer.YES;
				case VARIES -> Answer.VARIES;
				case DEPENDS -> Answer.DEPENDS;
			};
			default -> Answer.DEPENDS;
		};
	}
}
