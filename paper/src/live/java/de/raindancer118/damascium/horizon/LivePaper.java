package de.raindancer118.damascium.horizon;

import java.io.BufferedReader;
import java.io.IOException;
import java.io.InputStreamReader;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Duration;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.concurrent.TimeUnit;
import java.util.function.BooleanSupplier;

/** A server with Paper that only listens to this computer. */
final class LivePaper {
	static final int PORT = Integer.getInteger("port", 25597);

	final List<String> log = new CopyOnWriteArrayList<>();
	final Process process;

	/**
	 * @param plugin ours, or null for a server without it
	 * @param isLoud whether its log can be seen
	 */
	LivePaper(Path folder, Path paper, Path plugin, boolean isLoud, String... options) throws IOException {
		Files.createDirectories(folder.resolve("plugins"));
		if (plugin != null) {
			Files.copy(plugin, folder.resolve("plugins/damascium.jar"));
		}
		Files.writeString(folder.resolve("eula.txt"), "eula=true\n");
		Files.writeString(folder.resolve("server.properties"), """
				online-mode=false
				server-ip=127.0.0.1
				server-port=%d
				level-seed=118
				view-distance=6
				simulation-distance=4
				spawn-protection=0
				gamemode=creative
				white-list=false
				enforce-whitelist=false
				enforce-secure-profile=false
				""".formatted(PORT));
		var command = new ArrayList<>(List.of(Path.of(System.getProperty("java.home"), "bin/java").toString(), "-Xmx2G"));
		command.addAll(List.of(options));
		command.addAll(List.of("-jar", paper.toAbsolutePath().toString(), "nogui"));
		process = new ProcessBuilder(command).directory(folder.toFile()).redirectErrorStream(true).start();
		// Nobody else would stop it if we are stopped ourselves
		Runtime.getRuntime().addShutdownHook(new Thread(process::destroyForcibly));
		Thread.ofPlatform().daemon().start(() -> new BufferedReader(new InputStreamReader(process.getInputStream())).lines().forEach(line -> {
			log.add(line);
			if (isLoud) {
				System.out.println("  " + line);
			}
		}));
	}

	static boolean within(int seconds, BooleanSupplier condition) throws InterruptedException {
		for (long end = System.nanoTime() + TimeUnit.SECONDS.toNanos(seconds); System.nanoTime() < end; Thread.sleep(50)) {
			if (condition.getAsBoolean()) {
				return true;
			}
		}
		return condition.getAsBoolean();
	}

	boolean starts() throws InterruptedException {
		return within(150, () -> log.stream().anyMatch(line -> line.contains("Done (")));
	}

	void tell(String command) throws IOException {
		process.getOutputStream().write((command + "\n").getBytes());
		process.getOutputStream().flush();
	}

	/** @return whether the console says so after the command */
	boolean answers(String command, String expected) throws IOException, InterruptedException {
		return answers(command, expected, 20);
	}

	boolean answers(String command, String expected, int seconds) throws IOException, InterruptedException {
		int before = log.size();
		tell(command);
		return within(seconds, () -> log.subList(before, log.size()).stream().anyMatch(line -> line.contains(expected)));
	}

	Duration processorTime() {
		return process.toHandle().info().totalCpuDuration().orElse(Duration.ZERO);
	}

	/** @return whether it stopped by itself */
	boolean stop() throws IOException, InterruptedException {
		if (process.isAlive()) {
			tell("stop");
		}
		boolean isOver = process.waitFor(60, TimeUnit.SECONDS);
		process.destroyForcibly();
		return isOver;
	}
}
