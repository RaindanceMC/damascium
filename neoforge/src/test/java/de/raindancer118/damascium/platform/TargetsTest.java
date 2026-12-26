package de.raindancer118.damascium.platform;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.google.gson.JsonParser;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.List;
import java.util.regex.Pattern;
import org.junit.jupiter.api.Test;
import org.objectweb.asm.ClassReader;
import org.objectweb.asm.Type;
import org.objectweb.asm.tree.AbstractInsnNode;
import org.objectweb.asm.tree.AnnotationNode;
import org.objectweb.asm.tree.ClassNode;
import org.objectweb.asm.tree.FieldInsnNode;
import org.objectweb.asm.tree.MethodInsnNode;
import org.objectweb.asm.tree.MethodNode;

/**
 * The mixins are written with Fabric's Minecraft at hand. Where NeoForge has changed the place one of them waits for, the game would not
 * start.
 */
class TargetsTest {
	private static final Pattern CONFIG = Pattern.compile("(?m)^config = \"(.+)\"");
	private static final Pattern MEMBER = Pattern.compile("L([^;]+);([^:(]+):?(.*)");

	private final List<String> missing = new ArrayList<>();
	private int found;

	@Test
	void everyPlaceExistsOnNeoForge() throws IOException {
		for (var config : CONFIG.matcher(text("META-INF/neoforge.mods.toml")).results().toList()) {
			var mixins = JsonParser.parseString(text(config.group(1))).getAsJsonObject();
			var home = mixins.get("package").getAsString().replace('.', '/') + "/";
			for (var side : List.of("mixins", "client")) {
				if (mixins.has(side)) {
					for (var name : mixins.getAsJsonArray(side)) {
						check(read(home + name.getAsString().replace('.', '/')));
					}
				}
			}
		}
		assertEquals(List.of(), missing);
		assertTrue(found > 100, "Only found " + found);
	}

	private void check(ClassNode mixin) throws IOException {
		for (var annotation : mixin.invisibleAnnotations) {
			if (!annotation.desc.endsWith("/Mixin;")) {
				continue;
			}
			for (var type : values(annotation, "value")) {
				var target = read(((Type) type).getInternalName());
				if (target == null) {
					missing.add(((Type) type).getInternalName());
				} else {
					check(mixin, target);
				}
			}
			for (var name : values(annotation, "targets")) {
				var target = read(((String) name).replace('.', '/'));
				// Classes of other mods, which are not here
				if (target != null) {
					check(mixin, target);
				}
			}
		}
	}

	private void check(ClassNode mixin, ClassNode target) {
		for (var handler : mixin.methods) {
			for (var annotation : handler.visibleAnnotations == null ? List.<AnnotationNode>of() : handler.visibleAnnotations) {
				var selectors = values(annotation, "method");
				if (selectors.isEmpty() || values(annotation, "require").contains(0)) {
					continue;
				}
				var where = mixin.name + "." + handler.name + ": ";
				var methods = selectors.stream().flatMap(selector -> select(target, (String) selector).stream()).toList();
				note(!methods.isEmpty(), where + selectors);
				for (var at : values(annotation, "at")) {
					for (var place : values((AnnotationNode) at, "target")) {
						var member = MEMBER.matcher((String) place);
						if (member.matches()) {
							note(methods.stream().anyMatch(method -> uses(method, member.group(1), member.group(2), member.group(3))),
									where + place);
						}
					}
				}
			}
		}
	}

	private void note(boolean exists, String what) {
		if (exists) {
			found++;
		} else {
			missing.add(what);
		}
	}

	/** Like Mixin: a bare name means the first method called that, with an asterisk all of them. */
	private static List<MethodNode> select(ClassNode target, String selector) {
		int start = selector.startsWith("L") && selector.contains(";") && selector.indexOf(';') < (selector + "(").indexOf('(')
				? selector.indexOf(';') + 1
				: 0;
		int parameters = selector.indexOf('(');
		var name = selector.substring(start, parameters < 0 ? selector.length() : parameters);
		boolean all = name.endsWith("*");
		var bare = all ? name.substring(0, name.length() - 1) : name;
		return target.methods.stream()
				.filter(method -> method.name.equals(bare) && (parameters < 0 || method.desc.equals(selector.substring(parameters))))
				.limit(all ? Long.MAX_VALUE : 1).toList();
	}

	private static boolean uses(MethodNode method, String owner, String name, String descriptor) {
		for (AbstractInsnNode instruction : method.instructions) {
			boolean same = switch (instruction) {
				case MethodInsnNode call ->
					call.owner.equals(owner) && call.name.equals(name) && (descriptor.isEmpty() || call.desc.equals(descriptor));
				case FieldInsnNode field ->
					field.owner.equals(owner) && field.name.equals(name) && (descriptor.isEmpty() || field.desc.equals(descriptor));
				default -> false;
			};
			if (same) {
				return true;
			}
		}
		return false;
	}

	private static List<?> values(AnnotationNode annotation, String key) {
		for (int i = 0; annotation.values != null && i < annotation.values.size(); i += 2) {
			if (annotation.values.get(i).equals(key)) {
				var value = annotation.values.get(i + 1);
				return value instanceof List<?> list ? list : List.of(value);
			}
		}
		return List.of();
	}

	private static String text(String name) throws IOException {
		try (var in = TargetsTest.class.getResourceAsStream("/" + name)) {
			return new String(in.readAllBytes(), StandardCharsets.UTF_8);
		}
	}

	private static ClassNode read(String name) throws IOException {
		try (var in = TargetsTest.class.getClassLoader().getResourceAsStream(name + ".class")) {
			if (in == null) {
				return null;
			}
			var node = new ClassNode();
			new ClassReader(in).accept(node, ClassReader.SKIP_DEBUG | ClassReader.SKIP_FRAMES);
			return node;
		}
	}
}
