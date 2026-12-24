package de.raindancer118.damascium.shading;

import de.raindancer118.damascium.shaders.PackException;
import de.raindancer118.damascium.shaders.PackProperties;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/** The uniforms and variables that a pack calculates in shaders.properties */
final class CustomUniforms {
	private static final Logger LOG = LoggerFactory.getLogger("Damascium");
	private final Map<String, PackProperties.Custom> wishes = new LinkedHashMap<>();
	private final Map<String, UniformValue> values = new LinkedHashMap<>();
	private final Map<String, Expression.Node> nodes = new HashMap<>();
	private final Set<String> open = new HashSet<>();
	private final WorldUniforms world;

	CustomUniforms(List<PackProperties.Custom> customs, WorldUniforms world) {
		this.world = world;
		customs.forEach(custom -> wishes.put(custom.name(), custom));
		for (var name : wishes.keySet()) {
			try {
				value(name);
			} catch (PackException broken) {
				LOG.warn("The uniform {} of the shader pack stays 0: {}", name, broken.getMessage());
			}
		}
	}

	void addTo(Map<String, UniformValue> all) {
		all.putAll(values);
	}

	/** One may use another that stands further down. */
	private UniformValue value(String name) {
		var known = values.get(name);
		var wish = wishes.get(name);
		if (known != null || wish == null) {
			return known;
		}
		if (!open.add(name)) {
			throw new PackException(name + " needs itself or something broken");
		}
		var result = Expression.read(wish.expression(), this::node, () -> world.frameTime);
		char last = wish.type().charAt(wish.type().length() - 1);
		int size = Character.isDigit(last) ? last - '0' : 1;
		boolean whole = Set.of("int", "bool", "ivec2", "ivec3", "ivec4").contains(wish.type());
		var value = whole ? UniformValue.ints(size, false, to -> {
			float[] numbers = result.get();
			for (int i = 0; i < size; i++) {
				to[i] = (int) numbers[Math.min(i, numbers.length - 1)];
			}
		}) : UniformValue.floats(size, false, to -> {
			float[] numbers = result.get();
			for (int i = 0; i < size; i++) {
				to[i] = numbers[Math.min(i, numbers.length - 1)];
			}
		});
		values.put(name, value);
		return value;
	}

	private Expression.Node node(String name) {
		var known = nodes.get(name);
		if (known == null) {
			known = read(name);
			nodes.put(name, known);
		}
		return known;
	}

	private Expression.Node read(String name) {
		var own = value(name);
		var value = own == null ? world.values.get(name) : own;
		if (value == null) {
			return null;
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
