package de.raindancer118.damascium;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.google.gson.JsonParser;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.TreeSet;
import java.util.stream.Stream;
import org.junit.jupiter.api.Test;
import org.objectweb.asm.ClassReader;
import org.objectweb.asm.Type;
import org.objectweb.asm.tree.AnnotationNode;
import org.objectweb.asm.tree.ClassNode;
import org.objectweb.asm.tree.FieldNode;
import org.objectweb.asm.tree.MethodInsnNode;
import org.objectweb.asm.tree.MethodNode;

/** The benchmark hooks into Damascium by name. After a method was renamed, it would only fail once it is started. */
class BenchMixinsTest {
	private static final String OURS = "de/raindancer118/damascium/";

	private final TreeSet<String> missing = new TreeSet<>();

	@Test
	void namesWhatIsThere() throws IOException {
		int checked = 0;
		for (var name : mixins("damascium_duel.mixins.json", "damascium_duel.check.mixins.json")) {
			var mixin = mixin(name);
			for (var target : targets(mixin)) {
				if (target.startsWith(OURS)) {
					check(mixin, target(target));
					checked++;
				}
			}
		}
		assertEquals(new TreeSet<>(), missing);
		assertTrue(checked > 10, "Only found " + checked);
	}

	private static List<String> mixins(String... files) throws IOException {
		var mixins = new ArrayList<String>();
		for (var file : files) {
			var config = JsonParser.parseString(Files.readString(Path.of("src/bench/resources", file))).getAsJsonObject();
			var home = config.get("package").getAsString().replace('.', '/') + "/";
			for (var side : List.of("mixins", "client")) {
				if (config.has(side)) {
					config.getAsJsonArray(side).forEach(name -> mixins.add(home + name.getAsString()));
				}
			}
		}
		return mixins;
	}

	private void check(ClassNode mixin, ClassNode target) {
		for (var field : mixin.fields) {
			if (find(field.visibleAnnotations, "/Shadow;") != null) {
				require(hasField(target, field.name), mixin, target.name + "." + field.name);
			}
		}
		for (var method : mixin.methods) {
			for (var annotation : annotations(method)) {
				if (annotation.desc.endsWith("/Accessor;")) {
					var field = (String) value(annotation, "value");
					require(hasField(target, field), mixin, target.name + "." + field);
				}
				for (var name : strings(value(annotation, "method"))) {
					checkInjector(mixin, target, name, annotation);
				}
			}
		}
	}

	private void checkInjector(ClassNode mixin, ClassNode target, String name, AnnotationNode injector) {
		var into = target.methods.stream().filter(method -> name.equals(method.name) || name.equals(method.name + method.desc)).toList();
		require(!into.isEmpty(), mixin, target.name + "." + name);
		for (var at : nodes(value(injector, "at"))) {
			if (value(at, "target") instanceof String call && call.startsWith("L" + OURS)) {
				require(into.stream().anyMatch(method -> calls(method, call)), mixin, call);
			}
		}
	}

	private void require(boolean isThere, ClassNode mixin, String what) {
		if (!isThere) {
			missing.add(mixin.name.substring(mixin.name.lastIndexOf('/') + 1) + ": " + what);
		}
	}

	private static boolean hasField(ClassNode type, String name) {
		return type.fields.stream().map((FieldNode field) -> field.name).anyMatch(name::equals);
	}

	private static boolean calls(MethodNode method, String target) {
		return Stream.of(method.instructions.toArray())
				.anyMatch(each -> each instanceof MethodInsnNode call && target.equals("L" + call.owner + ";" + call.name + call.desc));
	}

	private static ClassNode mixin(String name) throws IOException {
		return parse(Files.readAllBytes(Path.of(System.getProperty("damascium.benchClasses"), name + ".class")));
	}

	private static ClassNode target(String name) throws IOException {
		try (var stream = BenchMixinsTest.class.getClassLoader().getResourceAsStream(name + ".class")) {
			assertTrue(stream != null, name);
			return parse(stream.readAllBytes());
		}
	}

	private static ClassNode parse(byte[] type) {
		var node = new ClassNode();
		new ClassReader(type).accept(node, ClassReader.SKIP_FRAMES);
		return node;
	}

	private static List<String> targets(ClassNode mixin) {
		var annotation = find(mixin.invisibleAnnotations, "/Mixin;");
		var targets = new ArrayList<String>();
		strings(value(annotation, "targets")).forEach(name -> targets.add(name.replace('.', '/')));
		if (value(annotation, "value") instanceof List<?> classes) {
			classes.forEach(type -> targets.add(((Type) type).getInternalName()));
		}
		return targets;
	}

	private static List<AnnotationNode> annotations(MethodNode method) {
		var all = new ArrayList<AnnotationNode>();
		if (method.visibleAnnotations != null) {
			all.addAll(method.visibleAnnotations);
		}
		if (method.invisibleAnnotations != null) {
			all.addAll(method.invisibleAnnotations);
		}
		return all;
	}

	private static AnnotationNode find(List<AnnotationNode> annotations, String end) {
		return annotations == null ? null : annotations.stream().filter(each -> each.desc.endsWith(end)).findFirst().orElse(null);
	}

	private static Object value(AnnotationNode annotation, String key) {
		if (annotation.values != null) {
			for (int i = 0; i < annotation.values.size(); i += 2) {
				if (annotation.values.get(i).equals(key)) {
					return annotation.values.get(i + 1);
				}
			}
		}
		return null;
	}

	private static List<String> strings(Object value) {
		return value instanceof List<?> list ? list.stream().map(String.class::cast).toList()
				: value == null ? List.of() : List.of((String) value);
	}

	private static List<AnnotationNode> nodes(Object value) {
		return value instanceof List<?> list ? list.stream().map(AnnotationNode.class::cast).toList()
				: value == null ? List.of() : List.of((AnnotationNode) value);
	}
}
