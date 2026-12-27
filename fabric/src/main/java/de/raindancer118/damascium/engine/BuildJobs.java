package de.raindancer118.damascium.engine;

import java.util.ArrayDeque;
import java.util.List;
import java.util.concurrent.ConcurrentLinkedQueue;
import net.minecraft.client.renderer.culling.Frustum;
import net.minecraft.world.phys.Vec3;
import org.slf4j.LoggerFactory;

/**
 * The sections on their way through the {@link Workers}. What is in view goes first. What nobody looks at, called spare here, has a queue
 * of its own and only gets what is left of the time.
 */
final class BuildJobs {
	private static final int LEAST = Workers.THREADS * 4;
	private static final int MOST = 1024;

	/** Takes over finished meshes on the render thread. */
	interface Receiver {
		/**
		 * @param mesh gets freed afterwards.
		 * @param from where the camera was when its quads got their order
		 */
		void install(Section section, Mesh mesh, Vec3 from);
	}

	/** @param build see {@link Section#build} */
	private record Built(Section section, int build, Mesh mesh, Vec3 from) {}

	private final Receiver receiver;
	private int running;
	private int most = LEAST;
	private final ConcurrentLinkedQueue<Built> built = new ConcurrentLinkedQueue<>();
	private int runningSpares;
	private int mostSpares = LEAST;
	private final ConcurrentLinkedQueue<Built> builtSpares = new ConcurrentLinkedQueue<>();
	/** Finished spares that wait for a quiet moment. */
	private final ArrayDeque<Built> waiting = new ArrayDeque<>();
	/** For the render thread, and only if it has to build something itself. */
	private Mesher ownMesher;
	private volatile boolean isClosed;

	BuildJobs(Receiver receiver) {
		this.receiver = receiver;
	}

	void start(Section section, Region region, Vec3 from, boolean isSpare) {
		section.building = true;
		section.spare = isSpare;
		if (isSpare) {
			runningSpares++;
		} else {
			running++;
		}
		int build = section.build;
		Workers.Job job = mesher -> {
			if (!isClosed) {
				(isSpare ? builtSpares : built).add(new Built(section, build, mesh(mesher, region, section, from), from));
				if (isClosed) {
					freeLate();
				}
			}
		};
		if (isSpare) {
			Workers.submitSpare(job);
		} else {
			Workers.submit(job);
		}
	}

	/** Whatever a worker is still building for the section comes too late. */
	void abandon(Section section) {
		section.build++;
		if (section.building) {
			if (section.spare) {
				runningSpares--;
			} else {
				running--;
			}
			section.building = false;
		}
	}

	/** A failed section stays empty. Without any result it would count as unfinished forever, so this is for errors as well. */
	private static Mesh mesh(Mesher mesher, Region region, Section section, Vec3 from) {
		try {
			return mesher.build(region, section.x, section.y, section.z, from);
		} catch (Throwable failure) {
			LoggerFactory.getLogger("Damascium").error("Cannot build section {} {} {}", section.x, section.y, section.z, failure);
			return new Mesh();
		}
	}

	/** Builds these before it returns, with the help of all workers. */
	void buildNow(List<Section> sections, List<Region> regions, Vec3 from) {
		if (ownMesher == null) {
			ownMesher = Workers.mesher.get();
		}
		var meshes = new Mesh[sections.size()];
		Workers.runNow(meshes.length, ownMesher, (mesher, i) -> meshes[i] = mesh(mesher, regions.get(i), sections.get(i), from));
		for (int i = 0; i < meshes.length; i++) {
			receiver.install(sections.get(i), meshes[i], from);
			meshes[i].free();
		}
	}

	/** Hands over what is finished, as far as there is time. */
	void takeOver(TimeBudget budget, Frustum frustum) {
		int done = 0;
		long end = budget.uploadEnd();
		Built next;
		while ((next = built.poll()) != null) {
			done++;
			install(next);
			if (System.nanoTime() > end) {
				break;
			}
		}
		takeOverSpares(budget, frustum, end);
		most = enoughFor(done);
	}

	/** Spares that came into view meanwhile go first. */
	private void takeOverSpares(TimeBudget budget, Frustum frustum, long end) {
		int done = 0;
		while (!builtSpares.isEmpty()) {
			waiting.add(builtSpares.poll());
			done++;
		}
		mostSpares = enoughFor(done);
		if (waiting.isEmpty()) {
			return;
		}
		for (var i = waiting.iterator(); i.hasNext() && System.nanoTime() < end;) {
			var next = i.next();
			if (frustum.isVisible(next.section.box)) {
				i.remove();
				install(next);
			}
		}
		long spareEnd = budget.spareEnd();
		while (!waiting.isEmpty()) {
			install(waiting.poll());
			if (System.nanoTime() > spareEnd) {
				break;
			}
		}
	}

	private void install(Built next) {
		try {
			if (next.build == next.section.build) {
				receiver.install(next.section, next.mesh, next.from);
			}
		} finally {
			next.mesh.free();
		}
	}

	/** @return how many jobs keep the workers busy until the next frame, however long that takes, if they finished so many in the last */
	private static int enoughFor(int done) {
		return Math.clamp(3L * done, LEAST, MOST);
	}

	/** @return how many sections in view may be on their way at the same time */
	int most() {
		return most;
	}

	boolean isFull() {
		return running >= most;
	}

	/** @param end when the time for copying blocks is over. A few jobs have to fit in anyway */
	boolean hasEnough(long end) {
		return isFull() || running >= LEAST && System.nanoTime() > end;
	}

	/** @return how many more spares may start */
	int roomForSpares() {
		return mostSpares - runningSpares;
	}

	int running() {
		return running + runningSpares;
	}

	boolean isClosed() {
		return isClosed;
	}

	void close() {
		isClosed = true;
		waiting.forEach(late -> late.mesh.free());
		freeLate();
	}

	/** Meshes that came after the end. */
	private void freeLate() {
		for (var queue : List.of(built, builtSpares)) {
			Built late;
			while ((late = queue.poll()) != null) {
				late.mesh.free();
			}
		}
	}
}
