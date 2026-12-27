package de.raindancer118.damascium.world;

import static org.junit.jupiter.api.Assertions.assertEquals;

import com.google.common.collect.ImmutableList;
import com.mojang.datafixers.util.Pair;
import it.unimi.dsi.fastutil.objects.ObjectArrayList;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Random;
import java.util.Set;
import java.util.TreeMap;
import java.util.function.Consumer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.ai.Brain;
import net.minecraft.world.entity.ai.behavior.Behavior;
import net.minecraft.world.entity.ai.behavior.BehaviorControl;
import net.minecraft.world.entity.ai.behavior.GateBehavior;
import net.minecraft.world.entity.ai.memory.MemoryModuleType;
import net.minecraft.world.entity.schedule.Activity;
import org.junit.jupiter.api.Test;

class VillagerRoutineTest {
	private static final List<Activity> ACTIVITIES;

	static {
		Chunks.HEIGHT.getHeight();
		ACTIVITIES = List.of(Activity.CORE, Activity.IDLE, Activity.WORK, Activity.PLAY, Activity.REST, Activity.MEET, Activity.PANIC);
	}

	/** Writes down that it was started, and may change what is active meanwhile. */
	private static final class Step implements BehaviorControl<LivingEntity> {
		final int id;
		final Activity switchesTo;
		final boolean runs;
		Set<Activity> active;
		List<Integer> started;

		Step(int id, Random random) {
			this.id = id;
			runs = random.nextInt(3) == 0;
			switchesTo = random.nextInt(6) == 0 ? ACTIVITIES.get(random.nextInt(ACTIVITIES.size())) : null;
		}

		@Override
		public Behavior.Status getStatus() {
			return runs ? Behavior.Status.RUNNING : Behavior.Status.STOPPED;
		}

		@Override
		public Set<MemoryModuleType<?>> getRequiredMemories() {
			return Set.of();
		}

		@Override
		public boolean tryStart(ServerLevel level, LivingEntity entity, long time) {
			started.add(id);
			if (switchesTo != null) {
				active.clear();
				active.add(Activity.CORE);
				active.add(switchesTo);
			}
			return false;
		}

		@Override
		public void tickOrStop(ServerLevel level, LivingEntity entity, long time) {}

		@Override
		public void doStop(ServerLevel level, LivingEntity entity, long time) {}

		@Override
		public String debugString() {
			return "step " + id;
		}
	}

	@Test
	void startsTheSameBehaviorsInTheSameOrder() {
		var random = new Random(4);
		for (int round = 0; round < 2000; round++) {
			var brain = new Brain<LivingEntity>();
			Map<Integer, Map<Activity, Set<BehaviorControl<? super LivingEntity>>>> plan = new TreeMap<>();
			var steps = new ArrayList<Step>();
			for (var activity : ACTIVITIES) {
				var own = new ArrayList<Step>();
				for (int i = random.nextInt(6); i > 0; i--) {
					var step = new Step(steps.size(), random);
					steps.add(step);
					own.add(step);
				}
				int priority = random.nextInt(4);
				var behaviors = ImmutableList.<Pair<Integer, Step>>builder();
				for (int i = 0; i < own.size(); i++) {
					behaviors.add(Pair.of(priority + i, own.get(i)));
				}
				brain.addActivity(activity, behaviors.build(), Set.of(), Set.of());
				for (int i = 0; i < own.size(); i++) {
					plan.computeIfAbsent(priority + i, key -> new HashMap<>()).computeIfAbsent(activity, key -> new LinkedHashSet<>())
							.add(own.get(i));
				}
			}
			var routine = new VillagerRoutine<>(plan);
			var running = new ObjectArrayList<BehaviorControl<? super LivingEntity>>();
			routine.addRunning(running);
			assertEquals(brain.getRunningBehaviors(), running);

			var before = Set.of(Activity.CORE, ACTIVITIES.get(1 + random.nextInt(6)));
			var expected = run(steps, before, active -> {
				for (var byActivity : plan.values()) {
					for (var entry : byActivity.entrySet()) {
						if (active.contains(entry.getKey())) {
							for (var step : entry.getValue()) {
								if (step.getStatus() == Behavior.Status.STOPPED) {
									step.tryStart(null, null, 0);
								}
							}
						}
					}
				}
			});
			assertEquals(expected, run(steps, before, active -> routine.startStopped(active, null, null, 0)));
		}
	}

	/** Ends sooner or later, sometimes together with the one after it. */
	private static final class Task implements BehaviorControl<LivingEntity> {
		private final int id;
		private final List<String> log;
		private final Task next;
		private int left;

		Task(int id, int left, Task next, List<String> log) {
			this.id = id;
			this.left = left;
			this.next = next;
			this.log = log;
		}

		@Override
		public Behavior.Status getStatus() {
			return left > 0 ? Behavior.Status.RUNNING : Behavior.Status.STOPPED;
		}

		@Override
		public Set<MemoryModuleType<?>> getRequiredMemories() {
			return Set.of();
		}

		@Override
		public boolean tryStart(ServerLevel level, LivingEntity entity, long time) {
			return true;
		}

		@Override
		public void tickOrStop(ServerLevel level, LivingEntity entity, long time) {
			log.add("tick " + id);
			left--;
			if (next != null && (id + time) % 3 == 0) {
				next.left = 0;
			}
		}

		@Override
		public void doStop(ServerLevel level, LivingEntity entity, long time) {
			log.add("stop " + id);
		}

		@Override
		public String debugString() {
			return "task " + id;
		}

		static List<Task> random(long seed, List<String> log) {
			var random = new Random(seed);
			var tasks = new ArrayList<Task>();
			for (int i = random.nextInt(6); i >= 0; i--) {
				tasks.add(0, new Task(i, random.nextInt(5) - 1, tasks.isEmpty() ? null : tasks.get(0), log));
			}
			return tasks;
		}
	}

	@Test
	void goesOnLikeAGate() {
		for (int seed = 0; seed < 3000; seed++) {
			var expected = new ArrayList<String>();
			var pairs = new ArrayList<Pair<? extends BehaviorControl<? super LivingEntity>, Integer>>();
			Task.random(seed, expected).forEach(task -> pairs.add(Pair.of(task, 1)));
			var gate = new GateBehavior<LivingEntity>(Map.of(), Set.of(), GateBehavior.OrderPolicy.ORDERED,
					GateBehavior.RunningPolicy.TRY_ALL, pairs);
			gate.tryStart(null, null, 0);
			var found = new ArrayList<String>();
			var tasks = List.<BehaviorControl<? super LivingEntity>>copyOf(Task.random(seed, found));
			for (int time = 0; gate.getStatus() == Behavior.Status.RUNNING; time++) {
				try {
					gate.tickOrStop(null, null, time);
				} catch (NullPointerException nobody) {
					// The last thing a gate does is asking the entity for its memories, and there is no entity
					assertEquals(Behavior.Status.STOPPED, gate.getStatus());
				}
				assertEquals(gate.getStatus() == Behavior.Status.RUNNING, VillagerRoutine.tickRunning(tasks, null, null, time));
				assertEquals(expected, found);
			}
		}
	}

	private static List<Integer> run(List<Step> steps, Set<Activity> before, Consumer<Set<Activity>> way) {
		var active = new HashSet<>(before);
		var started = new ArrayList<Integer>();
		for (var step : steps) {
			step.active = active;
			step.started = started;
		}
		way.accept(active);
		return started;
	}
}
