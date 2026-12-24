package de.raindancer118.damascium.models;

import java.io.IOException;
import java.io.StringReader;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.HashSet;
import java.util.List;
import java.util.Objects;
import java.util.Properties;
import java.util.function.BiPredicate;
import java.util.regex.PatternSyntaxException;
import net.minecraft.world.entity.Entity;

/** Which of several models an entity gets, from a .properties file next to them. The first rule whose {@link Conditions} are met counts. */
final class Rules {
	/** How long it takes until an entity gets asked again. */
	private static final int SOON_TICKS = 1;
	/** The same if a condition is slow. */
	private static final int LATER_TICKS = 20;
	private static final int NEVER = Integer.MAX_VALUE;

	/** @param weights added up, one for each model, or null if all of them have the same chance */
	private record Rule(int number, List<BiPredicate<Entity, Memory>> conditions, int[] models, int[] weights, int seedOffset,
			boolean isLikeVehicle) {}

	private final List<Rule> rules = new ArrayList<>();
	private int waitTicks = SOON_TICKS;

	private Rules() {}

	/** All models with the same chance, if there is no file. */
	static Rules any(int[] models) {
		var rules = new Rules();
		rules.rules.add(new Rule(0, List.of(), models, null, 0, false));
		rules.waitTicks = NEVER;
		return rules;
	}

	static Rules read(String text) {
		var properties = new Properties();
		try {
			properties.load(new StringReader(text));
		} catch (IOException | IllegalArgumentException nonsense) {
			throw new Broken(nonsense.getMessage());
		}
		var numbers = new HashSet<Integer>();
		for (var name : properties.stringPropertyNames()) {
			var words = name.split("\\.");
			if (words.length > 1 && words[1].matches("\\d{1,6}")) {
				numbers.add(Integer.parseInt(words[1]));
			}
		}
		var rules = new Rules();
		try {
			numbers.stream().sorted().map(number -> rules.rule(properties, number)).filter(Objects::nonNull).forEach(rules.rules::add);
		} catch (NumberFormatException | PatternSyntaxException nonsense) {
			throw new Broken(nonsense.getMessage());
		}
		return rules;
	}

	/** @return null if it does not say which models */
	private Rule rule(Properties properties, int number) {
		var models = value(properties, number, "models", "textures", "skins");
		if (models == null) {
			return null;
		}
		var conditions = conditions(properties, number);
		int[] weights = null;
		var given = value(properties, number, "weights");
		if (given != null) {
			weights = Patterns.numbers(given);
			Arrays.parallelPrefix(weights, Integer::sum);
		}
		var offset = value(properties, number, "seedOffset");
		return new Rule(number, conditions, Patterns.numbers(models), weights, offset == null ? 0 : Integer.parseInt(offset),
				"vehicle".equals(value(properties, number, "seedSource")));
	}

	private List<BiPredicate<Entity, Memory>> conditions(Properties properties, int number) {
		var conditions = new ArrayList<BiPredicate<Entity, Memory>>();
		for (var name : properties.stringPropertyNames()) {
			var words = name.split("\\.", 3);
			if (words.length < 2 || !words[1].equals(Integer.toString(number))) {
				continue;
			}
			var condition = Conditions.read(words[0], words.length > 2 ? words[2] : "", properties.getProperty(name).strip());
			if (condition != null) {
				conditions.add(condition);
			}
			if (condition instanceof NbtCondition nbt && nbt.isSlow()) {
				waitTicks = LATER_TICKS;
			}
		}
		return conditions;
	}

	/** @return the value of the first of these names that the file has, or null */
	private static String value(Properties properties, int number, String... names) {
		return Arrays.stream(names).map(name -> properties.getProperty(name + "." + number)).filter(Objects::nonNull).findFirst()
				.map(String::strip).orElse(null);
	}

	/** Finds out which model and which rule an entity has. Both are noted in what it remembers. */
	void choose(Entity entity, Memory memory) {
		// An entity that comes back into view starts to count again
		if (memory.model != 0 && entity.tickCount < memory.nextChoice && entity.tickCount + (long) waitTicks >= memory.nextChoice) {
			return;
		}
		memory.nextChoice = waitTicks == NEVER ? NEVER : entity.tickCount + waitTicks;
		for (var rule : rules) {
			if (areMet(rule.conditions, entity, memory)) {
				memory.rule = rule.number;
				memory.model = pick(rule, entity);
				return;
			}
		}
		memory.rule = 0;
		memory.model = 1;
	}

	private static boolean areMet(List<BiPredicate<Entity, Memory>> conditions, Entity entity, Memory memory) {
		for (var condition : conditions) {
			if (!condition.test(entity, memory)) {
				return false;
			}
		}
		return true;
	}

	/** Always the same model for the same entity. */
	private static int pick(Rule rule, Entity entity) {
		if (rule.models.length == 1) {
			return rule.models[0];
		}
		var source = rule.isLikeVehicle && entity.getVehicle() != null ? entity.getVehicle() : entity;
		double chance = Functions.random(source.getUUID().getLeastSignificantBits() + (double) rule.seedOffset);
		if (rule.weights == null || rule.weights.length != rule.models.length) {
			return rule.models[(int) (chance * rule.models.length)];
		}
		double at = chance * rule.weights[rule.weights.length - 1];
		int i = 0;
		while (i < rule.weights.length - 1 && at >= rule.weights[i]) {
			i++;
		}
		return rule.models[i];
	}
}
