package de.raindancer118.damascium.duel;

import java.lang.management.ManagementFactory;
import java.util.HashMap;
import java.util.Map;
import java.util.TreeMap;

/** Processor time per thread. Unlike the clock it hardly depends on what else the computer does. */
final class CpuTimes {
	private record Runner(long id, String name) {}

	private final Map<Runner, Long> nanos = new HashMap<>();

	private CpuTimes() {}

	static CpuTimes now() {
		var times = new CpuTimes();
		var bean = ManagementFactory.getThreadMXBean();
		for (var info : bean.getThreadInfo(bean.getAllThreadIds())) {
			if (info != null) {
				times.nanos.put(new Runner(info.getThreadId(), info.getThreadName().replaceAll("[0-9]+", "#")),
						Math.max(0, bean.getThreadCpuTime(info.getThreadId())));
			}
		}
		return times;
	}

	/** @return seconds by the name of the thread */
	Map<String, Double> since(CpuTimes before) {
		var spent = new TreeMap<String, Double>();
		nanos.forEach((thread, now) -> spent.merge(thread.name, (now - before.nanos.getOrDefault(thread, 0L)) / 1e9, Double::sum));
		return spent;
	}
}
