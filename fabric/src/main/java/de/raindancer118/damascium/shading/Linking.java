package de.raindancer118.damascium.shading;

import de.raindancer118.damascium.shaders.PackException;
import java.util.ArrayList;
import java.util.List;
import org.lwjgl.opengl.GL20C;

/** Gets programs from the disk or from the driver, bit by bit so that the window goes on in the meantime. */
final class Linking {
	/** @param index the place of its job */
	private record Work(int index, Linker.Begun program) {}

	private final Linker linker;
	final List<Linker.Job> jobs;
	/** What the driver works on. */
	private final List<Work> begun = new ArrayList<>();
	/** In the order of the jobs, 0 for what the driver refused. */
	final int[] programs;
	/** Why it did, null for all others. */
	final PackException[] refused;
	/** The first job that the driver does not know about. */
	private int next;
	private int done;

	Linking(Linker linker, List<Linker.Job> jobs) {
		this.linker = linker;
		this.jobs = jobs;
		programs = new int[jobs.size()];
		refused = new PackException[jobs.size()];
	}

	int total() {
		return jobs.size();
	}

	int done() {
		return done;
	}

	/**
	 * @param until when to stop, some of {@link System#nanoTime}
	 * @param most how many the driver may work on at the same time. What it has begun it also finishes.
	 * @return whether all of them are done
	 */
	boolean advance(long until, int most) {
		// Without an answer whether a program is ready, waiting for one at a time is all that is left
		int room = linker.tellsProgress() ? most : 1;
		boolean goesOn = true;
		while (goesOn && done < jobs.size() && System.nanoTime() < until) {
			boolean hasBegun = begin(until, room);
			goesOn = finish(until) || hasBegun;
		}
		return done == jobs.size();
	}

	private boolean begin(long until, int most) {
		int before = next;
		while (next < jobs.size() && begun.size() < most && System.nanoTime() < until) {
			begun.add(new Work(next, linker.begin(jobs.get(next))));
			next++;
		}
		return next > before;
	}

	private boolean finish(long until) {
		int before = done;
		for (var each = begun.iterator(); each.hasNext() && System.nanoTime() < until;) {
			var work = each.next();
			if (linker.tellsProgress() && !work.program.isReady()) {
				continue;
			}
			try {
				if (!work.program.finish()) {
					continue;
				}
				programs[work.index] = work.program.program;
			} catch (PackException broken) {
				refused[work.index] = broken;
			}
			each.remove();
			done++;
		}
		return done > before;
	}

	/** Lets go of all programs, also of the finished ones. */
	void delete() {
		begun.forEach(work -> work.program.delete());
		begun.clear();
		for (int program : programs) {
			GL20C.glDeleteProgram(program);
		}
	}
}
