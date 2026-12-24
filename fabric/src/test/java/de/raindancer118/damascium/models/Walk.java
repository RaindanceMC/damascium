package de.raindancer118.damascium.models;

import java.lang.reflect.Method;
import java.util.Arrays;
import java.util.HashMap;
import java.util.IdentityHashMap;
import java.util.LinkedHashMap;
import java.util.Map;

/**
 * Works out expressions term by term, slowly and without a class, as something to compare with. Minecraft has to put its parts back before
 * each frame.
 */
final class Walk {
	private final Variant variant;
	private final Map<Object, Double> remembered = new HashMap<>();
	private final Map<Term, Double> known = new IdentityHashMap<>();
	private Rig rig;

	Walk(Variant variant) {
		this.variant = variant;
	}

	Map<Place, Double> results(Rig rig) {
		this.rig = rig;
		known.clear();
		var results = new LinkedHashMap<Place, Double>();
		variant.program.results.forEach((place, term) -> results.put(place, Functions.sane(value(term))));
		remembered.putAll(results);
		return results;
	}

	private double value(Term term) {
		var before = known.get(term);
		if (before == null) {
			known.put(term, before = work(term));
		}
		return before;
	}

	private double work(Term term) {
		return switch (term.kind) {
			case CONSTANT -> term.value();
			case INPUT -> call(Arrays.stream(EntityMoment.class.getMethods()).filter(method -> method.getName().equals(term.what))
					.findFirst().orElseThrow());
			case CHOICE -> value(value(term.of[0]) != 0 ? term.of[1] : term.of[2]);
			case LOAD -> load((Place) term.what);
			case CALL -> operate(term);
		};
	}

	private double load(Place place) {
		if (place.kind() != Place.Kind.PART) {
			return remembered.getOrDefault(place, 0.0);
		}
		var piece = place.bone().piece;
		return piece == null ? place.channel().get(rig.parts(0)[variant.bones.indexOf(place.bone())])
				: remembered.getOrDefault(place, (double) piece.first(place.channel()));
	}

	private double operate(Term term) {
		var what = (String) term.what;
		if (what.equals("&&") || what.equals("||")) {
			boolean first = value(term.of[0]) != 0;
			return first == what.equals("||") ? first ? 1 : 0 : value(term.of[1]);
		}
		var of = Arrays.stream(term.of).mapToDouble(this::value).toArray();
		return switch (what) {
			case "+" -> of[0] + of[1];
			case "-" -> of[0] - of[1];
			case "*" -> of[0] * of[1];
			case "/" -> of[0] / of[1];
			case "!" -> 1 - of[0];
			case "<" -> of[0] < of[1] ? 1 : 0;
			case "<=" -> of[0] <= of[1] ? 1 : 0;
			case ">" -> of[0] > of[1] ? 1 : 0;
			case ">=" -> of[0] >= of[1] ? 1 : 0;
			case "==" -> (float) of[0] == (float) of[1] ? 1 : 0;
			case "!=" -> (float) of[0] != (float) of[1] ? 1 : 0;
			default -> {
				var method = Terms.FUNCTIONS.get(what);
				var given = new Object[of.length];
				for (int i = 0; i < of.length; i++) {
					given[i] = method.getParameterTypes()[i] == boolean.class ? (Object) (of[i] != 0) : of[i];
				}
				yield call(method, given);
			}
		};
	}

	private static double call(Method method, Object... given) {
		try {
			var result = method.invoke(null, given);
			return result instanceof Boolean truth ? truth ? 1 : 0 : ((Number) result).doubleValue();
		} catch (ReflectiveOperationException impossible) {
			throw new IllegalStateException(impossible);
		}
	}
}
