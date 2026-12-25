package de.raindancer118.damascium.shading;

import de.raindancer118.damascium.shaders.PackException;
import de.raindancer118.damascium.shaders.PackProperties;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/** The uniforms and variables that a pack calculates in shaders.properties. */
final class CustomUniforms {
	private static final Logger LOG = LoggerFactory.getLogger("Damascium");
	/** What was said already. A pack is read once for each dimension and by whoever prepares it, but the list stays the same. */
	private static final Set<String> SAID = ConcurrentHashMap.newKeySet();
	private static final Set<String> INTEGERS = Set.of("int", "bool", "ivec2", "ivec3", "ivec4");

	/** One of a newer Minecraft. Nobody can be in there. */
	private static final Expression.Node UNKNOWN_BIOME = ExpressionFunctions.number(() -> -1);

	private final WorldUniforms world;
	private final Map<String, PackProperties.Custom> customs = new LinkedHashMap<>();
	/** Those that are read already. */
	private final Map<String, UniformValue> values = new LinkedHashMap<>();
	/** What a name means in an expression, also for values that do not come from the pack. */
	private final Map<String, Expression.Node> nodes = new HashMap<>();
	/** Those that have begun to be read. One that is met again before it has a value needs itself. */
	private final Set<String> begun = new HashSet<>();

	CustomUniforms(List<PackProperties.Custom> customs, WorldUniforms world) {
		this.world = world;
		customs.forEach(custom -> this.customs.put(custom.name(), custom));
		for (var name : this.customs.keySet()) {
			try {
				value(name);
			} catch (PackException broken) {
				if (SAID.add(name + broken.getMessage())) {
					LOG.warn("The uniform {} of the shader pack stays 0: {}", name, broken.getMessage());
				}
			}
		}
	}

	void addTo(Map<String, UniformValue> all) {
		all.putAll(values);
	}

	/**
	 * One may use another that stands further down.
	 * @return null if the pack does not define it
	 */
	private UniformValue value(String name) {
		var known = values.get(name);
		var custom = customs.get(name);
		if (known != null || custom == null) {
			return known;
		}
		if (!begun.add(name)) {
			throw new PackException(name + " needs itself or something broken");
		}
		var result = Expression.read(custom.expression(), this::node, world.smoothed);
		int size = size(custom.type());
		UniformValue value;
		if (INTEGERS.contains(custom.type())) {
			value = UniformValue.ints(size, false, to -> {
				float[] numbers = result.get();
				for (int i = 0; i < size; i++) {
					to[i] = (int) numbers[Math.min(i, numbers.length - 1)];
				}
			});
		} else {
			value = UniformValue.floats(size, false, to -> {
				float[] numbers = result.get();
				for (int i = 0; i < size; i++) {
					to[i] = numbers[Math.min(i, numbers.length - 1)];
				}
			});
		}
		values.put(name, value);
		return value;
	}

	/** The last character of a vector says how many numbers it has. */
	private static int size(String type) {
		char last = type.charAt(type.length() - 1);
		return Character.isDigit(last) ? last - '0' : 1;
	}

	private Expression.Node node(String name) {
		var known = nodes.get(name);
		if (known == null) {
			known = createNode(name);
			nodes.put(name, known);
		}
		return known;
	}

	private Expression.Node createNode(String name) {
		var own = value(name);
		var value = own == null ? world.values.get(name) : own;
		if (value == null) {
			return name.startsWith("BIOME_") ? UNKNOWN_BIOME : null;
		}
		var numbers = new float[value.size()];
		return () -> {
			value.refresh(world.picture);
			for (int i = 0; i < numbers.length; i++) {
				numbers[i] = value.number(i);
			}
			return numbers;
		};
	}
}
