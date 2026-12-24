package de.raindancer118.damascium.ground;

import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.levelgen.SurfaceRules;
import net.minecraft.world.level.levelgen.SurfaceRules.ConditionSource;
import net.minecraft.world.level.levelgen.SurfaceRules.RuleSource;
import net.minecraft.world.level.levelgen.WorldGenerationContext;

/**
 * What the rules for the surface make of stone at each height below the surface, no matter what is around it. See docs/proof/ground.md,
 * theorem 7.
 */
final class BelowSurface {
	private enum Answer {
		/** For a condition: true. */
		YES,
		/** For a condition: false. For a rule: the stone stays what it is. */
		NO,
		/** The place decides, nothing else. */
		VARIES,
		/** Nobody knows without looking at the block and what is above it. */
		DEPENDS
	}

	/** From here on upwards the surroundings matter. */
	final int end;
	/** Whether that is only right below the surface level of a column. */
	final boolean hasSurface;
	private final WorldGenerationContext world;
	private final int bottom;
	/** An answer or a block for each height below the end. */
	private final Object[] answers;
	private boolean asksForSurface;

	BelowSurface(RuleSource rules, WorldGenerationContext world, BlockState stone, int bottom, int top) {
		this.world = world;
		this.bottom = bottom;
		answers = new Object[Math.max(top - bottom, 0)];
		int y = bottom;
		for (; y < top; y++) {
			var answer = ask(rules, y);
			if (answer == Answer.DEPENDS) {
				break;
			}
			answers[y - bottom] = answer == stone ? Answer.NO
					: answer instanceof BlockState state && !isSolid(state) ? Answer.VARIES : answer;
		}
		end = y;
		hasSurface = asksForSurface;
	}

	/** Heights, light, water and everything that ticks do not notice if one such block takes the place of another. */
	static boolean isSolid(BlockState state) {
		return !state.isAir() && state.blocksMotion() && state.getFluidState().isEmpty() && !state.isRandomlyTicking();
	}

	/** @return what stone at this height turns into, or null if it stays or that is not the same everywhere */
	BlockState becomes(int y) {
		return answers[y - bottom] instanceof BlockState state ? state : null;
	}

	/** @return whether every single stone at this height has to be asked for */
	boolean varies(int y) {
		return answers[y - bottom] == Answer.VARIES;
	}

	private Object ask(RuleSource rule, int y) {
		return switch (rule) {
			case SurfaceRules.BlockRuleSource block -> block.rule().state();
			case SurfaceRules.Bandlands bands -> Answer.VARIES;
			case SurfaceRules.TestRuleSource test -> {
				var condition = ask(test.ifTrue(), y);
				if (condition == Answer.NO) {
					yield Answer.NO;
				}
				var then = ask(test.thenRun(), y);
				yield condition == Answer.YES || then == Answer.NO || then == Answer.DEPENDS ? then : condition;
			}
			case SurfaceRules.SequenceRuleSource sequence -> {
				var first = Answer.NO;
				for (var part : sequence.sequence()) {
					var answer = ask(part, y);
					if (answer == Answer.DEPENDS) {
						yield answer;
					}
					if (answer == Answer.VARIES) {
						first = Answer.VARIES;
					} else if (answer != Answer.NO) {
						yield first == Answer.VARIES ? first : answer;
					}
				}
				yield first;
			}
			default -> Answer.DEPENDS;
		};
	}

	private Answer ask(ConditionSource condition, int y) {
		return switch (condition) {
			case SurfaceRules.AbovePreliminarySurface surface -> {
				asksForSurface = true;
				yield Answer.NO;
			}
			case SurfaceRules.VerticalGradientConditionSource gradient -> y <= gradient.trueAtAndBelow().resolveY(world) ? Answer.YES
					: y >= gradient.falseAtAndAbove().resolveY(world) ? Answer.NO : Answer.VARIES;
			case SurfaceRules.YConditionSource height when !height.addStoneDepth() && height.surfaceDepthMultiplier() == 0 ->
				y >= height.anchor().resolveY(world) ? Answer.YES : Answer.NO;
			case SurfaceRules.NotConditionSource not -> switch (ask(not.target(), y)) {
				case YES -> Answer.NO;
				case NO -> Answer.YES;
				case VARIES -> Answer.VARIES;
				case DEPENDS -> Answer.DEPENDS;
			};
			default -> Answer.DEPENDS;
		};
	}
}
