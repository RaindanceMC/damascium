package de.raindancer118.damascium.duel;

import java.io.IOException;
import java.io.UncheckedIOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Duration;
import java.util.ArrayList;
import java.util.List;
import jdk.jfr.Recording;

/**
 * Writes down what the threads are doing, with -Dduel.profile=true. Without it nothing here does anything. tools/hot.py reads the result.
 */
final class Profile {
	static final boolean WANTED = Boolean.getBoolean("duel.profile");
	private static final Duration PERIOD = Duration.ofMillis(Integer.getInteger("duel.period", 5));

	private static Recording recording;
	/** When each frame ended and how long it took, to find what the slowest ones did. */
	private static final List<String> FRAMES = new ArrayList<>();

	private Profile() {}

	static void begin() {
		FRAMES.clear();
		if (!WANTED) {
			return;
		}
		recording = new Recording();
		recording.enable("jdk.ExecutionSample").withPeriod(PERIOD);
		recording.enable("jdk.NativeMethodSample").withPeriod(PERIOD);
		recording.enable("jdk.GCPhasePause");
		recording.start();
	}

	static void frame(double ms) {
		if (recording != null) {
			FRAMES.add(System.currentTimeMillis() + " " + ms);
		}
	}

	static void end(String key) {
		end(Output.FOLDER, key);
	}

	static void end(Path folder, String key) {
		if (recording == null) {
			return;
		}
		var name = key.replace('/', '-');
		try (var finished = recording) {
			finished.stop();
			finished.dump(folder.resolve(name + ".jfr"));
			if (!FRAMES.isEmpty()) {
				Files.write(folder.resolve(name + "-frames.txt"), FRAMES);
			}
		} catch (IOException failure) {
			throw new UncheckedIOException(failure);
		}
		recording = null;
	}
}
