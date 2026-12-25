package de.raindancer118.damascium.shaders;

import java.util.HashMap;
import java.util.List;
import java.util.Map;

/**
 * What stands in one stage for the names that a pack takes for granted. The {@link Inputs} come first, then the {@link LegacyValues}. What
 * a value needs itself, like an input from the vertex shader, is declared on the way.
 */
final class StageValues {
	/** In front of everything that the vertex shader calculates for a later stage, then comes the number of that stage. */
	private static final String PASSED = "iris_pass";

	private final Stage stage;
	private final String place;
	private final Inputs inputs;
	private final AlphaTest alphaTest;
	private final Declarations declarations;
	private final Map<String, List<Token>> builtIns = new HashMap<>();

	StageValues(Stage stage, String place, Inputs inputs, AlphaTest alphaTest, Declarations declarations) {
		this.stage = stage;
		this.place = place;
		this.inputs = inputs;
		this.alphaTest = alphaTest;
		this.declarations = declarations;
	}

	/** Makes sure that what a name stands for is written down. A name that nobody knows belongs to GLSL, or is just a local variable. */
	void need(String name) {
		if (!declarations.need(name)) {
			declare(name);
		}
	}

	/** Packs may use the names of the game without a declaration. If it is just a local variable, one more in front does not matter. */
	private void declare(String name) {
		var declaration = LegacyValues.declaration(name);
		if (declaration != null) {
			declarations.need(declarations.add(Item.parse(declaration, place).getFirst()));
			return;
		}
		var attribute = stage == Stage.VERTEX ? attribute(name) : null;
		var value = attribute == null ? uniform(name) : attribute;
		if (value != null) {
			var variable = calculated(Item.variable("", LegacyValues.type(name, value), name, ""), value);
			declarations.need(attribute == null ? declarations.add(variable) : declarations.addAttribute(variable));
		}
	}

	/** What the caller calculates instead of an attribute, or null. */
	Inputs.Value attribute(String name) {
		return inputs.vertex.getOrDefault(name, LegacyValues.attribute(name));
	}

	/** What the caller calculates instead of a uniform, or null. */
	Inputs.Value uniform(String name) {
		var passed = inputs.passed.get(name);
		if (passed != null) {
			return stage == Stage.VERTEX ? passed : new Inputs.Value(passed.type(), handedOn(name, passed.type()));
		}
		if (name.equals("alphaTestRef")) {
			return new Inputs.Value("float", alphaLimit());
		}
		return inputs.everywhere.getOrDefault(name, LegacyValues.uniform(name));
	}

	/** The item as a variable that is calculated instead of coming from outside. */
	static Item calculated(Item item, Inputs.Value value) {
		return Item.variable("", item.typeName(), item.name(),
				"= " + Type.convert(value.expression(), value.type(), item.typeName()));
	}

	/** What stands for a name with gl_ in this stage, or null. */
	List<Token> builtIn(String name) {
		return builtIns.computeIfAbsent(name, any -> {
			var value = builtInValue(name);
			if (value == null) {
				return null;
			}
			String type = LegacyValues.type(name, value);
			return type.equals(value.type()) ? List.of(value.tokens()) : Lexer.list(Type.convert(value.expression(), value.type(), type));
		});
	}

	private Inputs.Value builtInValue(String name) {
		var own = stage == Stage.VERTEX ? inputs.vertex.get(name) : null;
		if (own == null) {
			own = inputs.everywhere.get(name);
		}
		if (own == null && stage == Stage.VERTEX && name.equals("gl_MultiTexCoord3")) {
			own = middleOfSprite();
		}
		if (own != null) {
			return own;
		}
		var attribute = stage == Stage.VERTEX ? LegacyValues.attribute(name) : null;
		return attribute == null ? LegacyValues.uniform(name) : attribute;
	}

	/** Very old packs know mc_midTexCoord under the number of its texture unit. */
	private Inputs.Value middleOfSprite() {
		if (!inputs.kept.contains("mc_midTexCoord")) {
			return inputs.vertex.get("mc_midTexCoord");
		}
		if (declarations.isKnown("mc_midTexCoord")) {
			return null;
		}
		declarations.add(Item.variable("in", "vec4", "mc_midTexCoord", ""));
		return new Inputs.Value("vec4", "mc_midTexCoord");
	}

	/** What the alpha is compared with, as GLSL. */
	String alphaLimit() {
		if (!Float.isNaN(alphaTest.limit())) {
			return String.valueOf(alphaTest.limit());
		}
		var alpha = inputs.passed.get(AlphaTest.VERTEX_ALPHA);
		if (alpha == null) {
			throw new IllegalArgumentException("This alpha test needs inputs that pass on " + AlphaTest.VERTEX_ALPHA);
		}
		return stage == Stage.VERTEX ? alpha.expression() : handedOn(AlphaTest.VERTEX_ALPHA, "float");
	}

	/**
	 * Declares what the vertex shader calculated for this stage.
	 *
	 * @return how to read it
	 */
	private String handedOn(String name, String type) {
		String link = PASSED + stage.ordinal() + "_" + name;
		if (!declarations.isKnown(link)) {
			declarations
					.add(Item.variable(inputs.blended.contains(name) ? "in" : "flat in", type, link, stage == Stage.FRAGMENT ? "" : "[]"));
		}
		return switch (stage) {
			case FRAGMENT -> link;
			case CONTROL -> link + "[gl_InvocationID]";
			default -> link + "[0]";
		};
	}

	/** Whether a later stage asked the vertex shader for this with {@link #handedOn}. */
	static boolean isHandedOn(String link) {
		return link.startsWith(PASSED);
	}

	/** What this stage writes for a later one that asked for the link, as GLSL. */
	String handOn(String link) {
		String name = link.substring(link.indexOf('_', PASSED.length()) + 1);
		var value = inputs.passed.get(name);
		return stage == Stage.VERTEX ? value.expression() : handedOn(name, value.type());
	}
}
