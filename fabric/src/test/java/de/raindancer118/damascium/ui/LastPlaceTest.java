package de.raindancer118.damascium.ui;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assumptions.assumeFalse;

import de.raindancer118.damascium.platform.Platform;
import java.io.IOException;
import java.nio.file.Files;
import org.junit.jupiter.api.Test;

class LastPlaceTest {
	/** The title screen has a button that leads there, and asks for the name in every frame. */
	@Test
	void aBrokenPictureDoesNotTakeThePlaceWithIt() throws IOException {
		var folder = Platform.configFolder().resolve("damascium");
		var place = folder.resolve("last-place.properties");
		var picture = folder.resolve("last-place.png");
		assumeFalse(Files.exists(place) || Files.exists(picture), "Somebody played here");
		Files.createDirectories(folder);
		try {
			Files.writeString(place, "server=true\naddress=play.example.org\nname=Somewhere\n");
			Files.writeString(picture, "This is not a picture, but it is longer than the first bytes of one");
			assertEquals(0, LastPlace.picture());
			assertEquals("Somewhere", LastPlace.name());
		} finally {
			Files.deleteIfExists(place);
			Files.deleteIfExists(picture);
		}
	}
}
