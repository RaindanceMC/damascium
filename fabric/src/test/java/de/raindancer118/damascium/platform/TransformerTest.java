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
	/** If one of these is missing, a start can wait forever: LWJGL loads the same class at about that time. */
	@Test
	void whatMixinExtrasNeedsIsLoadedBeforeThereAreHelpers() throws IOException {
		var jar = Path.of(URI.create(WrapOperation.class.getProtectionDomain().getCodeSource().getLocation().toString()));
		try (var files = FileSystems.newFileSystem(jar)) {
			var mentioned = TransformerGuests.mentionedIn(files.getPath("/"));
			assertEquals(Set.of("sun.misc.Unsafe"), mentioned);
			assertTrue(ClassList.read("first").containsAll(mentioned));

			var mod = JsonParser.parseString(Files.readString(files.getPath("fabric.mod.json"))).getAsJsonObject();
			assertEquals(Transformer.KNOWN_EXTRAS, mod.get("version").getAsString(),
					"Newer ones are read at every start until this is raised");
		}
	}
}
