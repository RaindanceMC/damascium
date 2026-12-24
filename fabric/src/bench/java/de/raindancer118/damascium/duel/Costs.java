package de.raindancer118.damascium.duel;

import com.sun.management.HotSpotDiagnosticMXBean;
import com.sun.management.OperatingSystemMXBean;
import com.sun.management.ThreadMXBean;
import java.io.IOException;
import java.lang.management.ManagementFactory;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Map;
import java.util.TreeMap;
import java.util.regex.Pattern;
import javax.management.JMException;
import javax.management.ObjectName;

/** What a fighter takes from the computer besides time per frame. */
final class Costs {
	private Costs() {}

	/** Seconds since the launch of the JVM, on the clock and on the processor. Unlike the clock, the other two survive a busy computer. */
	static String sinceLaunch() {
		var system = (OperatingSystemMXBean) ManagementFactory.getOperatingSystemMXBean();
		var threads = (ThreadMXBean) ManagementFactory.getThreadMXBean();
		return String.format("%.2f s, cpu %.1f s, allocated %.0f MB", ManagementFactory.getRuntimeMXBean().getUptime() / 1e3,
				system.getProcessCpuTime() / 1e9, threads.getTotalThreadAllocatedBytes() / 1048576.0);
	}

	/** Also leaves a list of what fills the heap in the given file. */
	static String memory(Path histogram) {
		try {
			// A histogram of the living objects needs a full collection, which System.gc() is not allowed to do here
			var classes = ManagementFactory.getPlatformMBeanServer().invoke(new ObjectName("com.sun.management:type=DiagnosticCommand"),
					"gcClassHistogram", new Object[] {new String[0]}, new String[] {String[].class.getName()});
			Files.writeString(histogram, (String) classes);
			if (Boolean.getBoolean("duel.dump")) {
				var dump = histogram.resolveSibling("heap.hprof");
				Files.deleteIfExists(dump);
				ManagementFactory.getPlatformMXBean(HotSpotDiagnosticMXBean.class).dumpHeap(dump.toString(), true);
			}
		} catch (JMException | IOException failure) {
			throw new IllegalStateException(failure);
		}
		var memory = ManagementFactory.getMemoryMXBean();
		return String.format("heap %.0f MB, other java %.0f MB, process %.0f MB, graphics card %s MB",
				memory.getHeapMemoryUsage().getUsed() / 1048576.0, memory.getNonHeapMemoryUsage().getUsed() / 1048576.0, resident(),
				graphics());
	}

	/** Processor time in seconds by the name of the thread, with those of the JVM itself that Java does not tell about. Only on Linux. */
	static Map<String, Double> threads() {
		var spent = new TreeMap<String, Double>();
		try (var tasks = Files.newDirectoryStream(Path.of("/proc/self/task"))) {
			for (var task : tasks) {
				try {
					var stat = Files.readString(task.resolve("stat"));
					int end = stat.lastIndexOf(')');
					var rest = stat.substring(end + 2).split(" ");
					spent.merge(stat.substring(stat.indexOf('(') + 1, end).replaceAll("[0-9]+", "#"),
							(Long.parseLong(rest[11]) + Long.parseLong(rest[12])) / 100D, Double::sum);
				} catch (IOException gone) {
					// It just ended
				}
			}
		} catch (IOException unknown) {
			return Map.of();
		}
		return spent;
	}

	private static double resident() {
		try {
			return Files.readAllLines(Path.of("/proc/self/status")).stream().filter(line -> line.startsWith("VmRSS"))
					.mapToDouble(line -> Double.parseDouble(line.replaceAll("[^0-9]", ""))).sum() / 1024;
		} catch (IOException unknown) {
			return Double.NaN;
		}
	}

	private static String graphics() {
		try {
			var process = new ProcessBuilder("nvidia-smi").redirectErrorStream(true).start();
			var text = new String(process.getInputStream().readAllBytes(), StandardCharsets.UTF_8);
			var found = Pattern.compile("\\s" + ProcessHandle.current().pid() + "\\s.*?(\\d+)MiB").matcher(text);
			return found.find() ? found.group(1) : "?";
		} catch (IOException unknown) {
			return "?";
		}
	}
}
