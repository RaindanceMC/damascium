package de.raindancer118.damascium.duel;

import net.minecraft.client.Minecraft;

/** How long the server needs for a tick when it does not have to wait for the next one. */
final class TickSprint {
	private static final int TICKS = 600;

	private final String key;
	private long started;
	private CpuTimes before;

	private TickSprint(String key) {
		this.key = key;
	}

	static void plan(String key) {
		var sprint = new TickSprint(key);
		Steps.add(sprint::start);
		Steps.add(sprint::finish);
	}

	private void start() {
		Profile.begin();
		before = CpuTimes.now();
		started = System.nanoTime();
		Duel.command("tick sprint " + TICKS);
		Steps.pause(0.2);
	}

	private void finish() {
		if (Minecraft.getInstance().getSingleplayerServer().tickRateManager().isSprinting()) {
			Steps.addFirst(this::finish);
			return;
		}
		double ms = (System.nanoTime() - started) / 1e6;
		double cpu = CpuTimes.now().since(before).getOrDefault("Server thread", 0D) * 1e3;
		Profile.end(key);
		System.out.println("DUEL %-22s tick %.3f ms  cpu %.3f ms".formatted(key, ms / TICKS, cpu / TICKS));
	}
}
