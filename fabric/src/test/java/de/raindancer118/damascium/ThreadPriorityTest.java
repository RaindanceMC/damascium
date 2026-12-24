package de.raindancer118.damascium;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.concurrent.Callable;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.FutureTask;
import net.minecraft.*;
import net.minecraft.util.*;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.condition.EnabledOnOs;
import org.junit.jupiter.api.condition.OS;

/** Util is in another package on 26. */
@EnabledOnOs(OS.LINUX)
class ThreadPriorityTest {
	/** See proc_pid_stat(5). The name comes before and may contain anything. */
	private static int own() throws Exception {
		var stat = Files.readString(Path.of("/proc/thread-self/stat"));
		return Integer.parseInt(stat.substring(stat.lastIndexOf(')') + 2).split(" ")[16]);
	}

	private static <T> T elsewhere(Callable<T> job) throws Exception {
		var task = new FutureTask<>(job);
		var thread = new Thread(task);
		thread.start();
		return task.get();
	}

	@Test
	void onlyWhoAsksStepsBack() throws Exception {
		int before = own();
		assertEquals(Math.min(19, before + 5), elsewhere(() -> {
			ThreadPriority.stepBack();
			return own();
		}));
		assertEquals(before, own());
		assertEquals(before, elsewhere(ThreadPriorityTest::own));
	}

	@Test
	void minecraftsHelpersStepBack() throws Exception {
		int before = own();
		var seen = CompletableFuture.supplyAsync(() -> {
			try {
				return Thread.currentThread().getName() + " " + own();
			} catch (Exception failure) {
				throw new IllegalStateException(failure);
			}
		}, Util.backgroundExecutor()).get();
		assertTrue(seen.matches("Worker-Main-\\d+ " + Math.min(19, before + 5)), seen);
	}
}
