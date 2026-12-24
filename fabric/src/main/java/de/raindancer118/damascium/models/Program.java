package de.raindancer118.damascium.models;

import java.lang.reflect.Method;
import java.lang.reflect.Modifier;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.stream.Collectors;

/** The expressions of one model in the order they are worked out, each with the results of those before instead of their names. */
final class Program {
	/** What can be asked about the entity, by the name in packs */
	private static final Map<String, Method> INPUTS = Arrays.stream(EntityMoment.class.getDeclaredMethods())
			.filter(method -> Modifier.isPublic(method.getModifiers()))
			.collect(Collectors.toUnmodifiableMap(method -> method.getName().replaceAll("([A-Z])", "_$1").toLowerCase(Locale.ROOT),
					method -> method));

	interface Bones {
		/**
		 * @param name what comes before the last dot
		 * @param from the piece that has the expression
		 * @return null if there is no such part
		 */
		Bone find(String name, Channel channel, Shape.Piece from);
	}

	record Step(Place place, Term term) {}

	final Terms terms = new Terms();
	/** Everything that was given a value, and the last one it was given */
	final Map<Place, Term> results = new LinkedHashMap<>();
	/** Everything whose value from before matters */
	final Set<Place> loaded = new LinkedHashSet<>();
	final List<Step> steps = new ArrayList<>();
	private final Bones bones;

	Program(Bones bones) {
		this.bones = bones;
	}

	void add(String name, String expression, Shape.Piece from) {
		var place = place(name, from);
		if (place == null) {
			throw new Broken("there is nothing with this name");
		}
		var term = Grammar.read(expression, terms, variable -> variable(variable, from));
		term = place.isTruth() ? terms.asTruth(term) : terms.asNumber(term);
		results.put(place, term);
		steps.add(new Step(place, term));
	}

	private Term variable(String name, Shape.Piece from) {
		var input = INPUTS.get(name);
		if (input != null) {
			return terms.input(input);
		}
		var place = place(name, from);
		if (place == null) {
			return null;
		}
		var known = results.get(place);
		if (known != null) {
			return known;
		}
		loaded.add(place);
		return terms.load(place);
	}

	private Place place(String name, Shape.Piece from) {
		int dot = name.indexOf('.');
		if (dot < 0) {
			return null;
		}
		var rest = name.substring(dot + 1);
		switch (name.substring(0, dot)) {
			case "var" -> {
				return Place.of(Place.Kind.MEMORY, rest, false);
			}
			case "varb" -> {
				return Place.of(Place.Kind.MEMORY, rest, true);
			}
			case "global_var" -> {
				return Place.of(Place.Kind.SHARED, rest, false);
			}
			case "global_varb" -> {
				return Place.of(Place.Kind.SHARED, rest, true);
			}
			case "render" -> {
				return EntityOffsets.of(rest) == null ? null : Place.of(Place.Kind.AROUND, rest, false);
			}
			default -> {
			}
		}
		int last = name.lastIndexOf('.');
		var channel = Channel.of(name.substring(last + 1));
		var bone = channel == null ? null : bones.find(name.substring(0, last), channel, from);
		if (bone == null) {
			return null;
		}
		bone.isUsed = true;
		return Place.of(bone, channel);
	}
}
