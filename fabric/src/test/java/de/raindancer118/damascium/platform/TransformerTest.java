package de.raindancer118.damascium.platform;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.google.gson.JsonParser;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import de.raindancer118.damascium.start.ClassList;
import de.raindancer118.damascium.start.TransformerGuests;
import java.io.IOException;
import java.net.URI;
import java.nio.file.FileSystems;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Set;
import org.junit.jupiter.api.Test;

class TransformerTest {
	/**
	 * If one of these is missing, a start can wait forever: LWJGL asks for sun.misc.Unsafe at about the same time, and a mod may use ASM.
	 */
	@Test
	void whatMixinExtrasNeedsIsLoadedBeforeThereAreHelpers() throws IOException {
		var jar = Path.of(URI.create(WrapOperation.class.getProtectionDomain().getCodeSource().getLocation().toString()));
		try (var files = FileSystems.newFileSystem(jar)) {
			var mentioned = TransformerGuests.mentionedIn(files.getPath("/"));
			assertTrue(mentioned.contains("sun.misc.Unsafe") && mentioned.contains("org.objectweb.asm.tree.ClassNode"),
					mentioned::toString);
			ClassList.read("first").forEach(mentioned::remove);
			assertEquals(Set.of(), mentioned, "To be added to first.classes");

			var mod = JsonParser.parseString(Files.readString(files.getPath("fabric.mod.json"))).getAsJsonObject();
			assertEquals(Transformer.KNOWN_EXTRAS, mod.get("version").getAsString(),
					"Newer ones are read at every start until this is raised");
		}
	}
}
