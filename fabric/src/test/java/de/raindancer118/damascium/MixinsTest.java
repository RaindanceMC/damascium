package de.raindancer118.damascium;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import de.raindancer118.damascium.batch.Cubes;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.TreeMap;
import java.util.TreeSet;
import net.minecraft.client.model.geom.ModelPart;
import net.minecraft.world.entity.Entity;
import org.junit.jupiter.api.Test;
import org.objectweb.asm.ClassReader;
import org.objectweb.asm.Type;
import org.objectweb.asm.tree.AnnotationNode;
import org.objectweb.asm.tree.ClassNode;

/** Loads everything that Damascium changes. A mixin that does not find its place would only be noticed in the game otherwise. */
class MixinsTest {
	private static final Path RESOURCES = Path.of("src/main/resources");
	private static final ClassLoader LOADER = MixinsTest.class.getClassLoader();

	@Test
	void everyMixinFindsItsPlace() throws IOException {
		var targets = new TreeSet<String>();
		for (var config : json("fabric.mod.json").getAsJsonArray("mixins")) {
			var mixins = json(config.getAsString());
			var home = mixins.get("package").getAsString().replace('.', '/') + "/";
			for (var side : List.of("mixins", "client")) {
				if (mixins.has(side)) {
					for (var name : mixins.getAsJsonArray(side)) {
						targets.addAll(targets(home + name.getAsString().replace('.', '/')));
					}
				}
			}
		}
		var broken = new TreeMap<String, String>();
		for (var target : targets) {
			try {
				Class.forName(target, false, LOADER);
			} catch (ClassNotFoundException | LinkageError | RuntimeException failure) {
				Throwable reason = failure;
				while (reason.getCause() != null) {
					reason = reason.getCause();
				}
				broken.put(target, reason.toString());
			}
		}
		assertEquals(new TreeMap<>(), broken);
		assertTrue(targets.size() > 80, "Only found " + targets.size());
	}

	/** Otherwise every shortcut would be off without anybody noticing. */
	@Test
	void nobodyElseIsInTheWay() {
		assertTrue(ForeignMixins.isChanged(String.class, "length"));
		assertTrue(Cubes.ARE_MINECRAFTS);
		assertFalse(ForeignMixins.isChanged(ModelPart.class, "damascium$draw"));
		assertFalse(ForeignMixins.isChanged(ModelPart.Cube.class, "damascium$write"));
		assertFalse(ForeignMixins.isChanged(Entity.class, "damascium$collect"));
	}

	private static List<String> targets(String mixin) throws IOException {
		var node = new ClassNode();
		try (var stream = LOADER.getResourceAsStream(mixin + ".class")) {
			new ClassReader(stream).accept(node, ClassReader.SKIP_CODE);
		}
		var targets = new ArrayList<String>();
		for (var annotation : node.invisibleAnnotations) {
			if (annotation.desc.endsWith("/Mixin;")) {
				values(annotation, "value").forEach(type -> targets.add(((Type) type).getClassName()));
				// Classes of other mods, which are not here
				values(annotation, "targets").stream().map(String.class::cast)
						.filter(name -> LOADER.getResource(name.replace('.', '/') + ".class") != null)
						.forEach(name -> targets.add(name.replace('/', '.')));
			}
		}
		return targets;
	}

	private static List<?> values(AnnotationNode annotation, String name) {
		int at = annotation.values == null ? -1 : annotation.values.indexOf(name);
		return at < 0 ? List.of() : (List<?>) annotation.values.get(at + 1);
	}

	private static JsonObject json(String file) throws IOException {
		return JsonParser.parseString(Files.readString(RESOURCES.resolve(file))).getAsJsonObject();
	}
}
