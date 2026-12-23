package de.raindancer118.damascium.duel;

import java.io.IOException;
import java.io.UncheckedIOException;
import java.nio.file.Path;
import java.time.Duration;
import jdk.jfr.Recording;

/** Writes down what the threads are doing, with -Dduel.profile=true. tools/hot.py reads it. */
final class Profile {
	private Profile() {
	}

	/** @return null if nobody asked for it */
	static Recording start() {
		if (!Boolean.getBoolean("duel.profile")) {
			return null;
		}
		var profile = new Recording();
		var period = Duration.ofMillis(Integer.getInteger("duel.period", 5));
		profile.enable("jdk.ExecutionSample").withPeriod(period);
		profile.enable("jdk.NativeMethodSample").withPeriod(period);
		profile.enable("jdk.GCPhasePause");
		profile.start();
		return profile;
	}

	static void stop(Recording profile, Path folder, String key) {
		try (profile) {
			profile.stop();
			profile.dump(folder.resolve(key.replace('/', '-') + ".jfr"));
		} catch (IOException failure) {
			throw new UncheckedIOException(failure);
		}
	}
}
