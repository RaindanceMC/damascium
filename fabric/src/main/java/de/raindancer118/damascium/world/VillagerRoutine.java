package de.raindancer118.damascium.world;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Set;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.ai.behavior.Behavior;
import net.minecraft.world.entity.ai.behavior.BehaviorControl;
import net.minecraft.world.entity.schedule.Activity;

/**
 * A flat list of all behaviors in a brain, in the order in which they are considered. The brain keeps them in maps inside of maps and walks
 * through all of these three times per tick, although they hardly ever change. Lemma "VillagerRoutine" of docs/proof/world.md.
 */
public final class VillagerRoutine<B extends BehaviorControl<?>> {
	/** For each group of behaviors the activity it belongs to. */
	private final Activity[] activities;
	private final BehaviorControl<?>[][] behaviors;

	public VillagerRoutine(Map<Integer, Map<Activity, Set<B>>> behaviorsByPriority) {
		var activities = new ArrayList<Activity>();
		var behaviors = new ArrayList<BehaviorControl<?>[]>();
		for (var behaviorsByActivity : behaviorsByPriority.values()) {
			behaviorsByActivity.forEach((activity, group) -> {
				activities.add(activity);
				behaviors.add(group.toArray(BehaviorControl<?>[]::new));
			});
		}
		this.activities = activities.toArray(Activity[]::new);
		this.behaviors = behaviors.toArray(BehaviorControl<?>[][]::new);
	}

	/** Tries to start every stopped behavior of the active activities. */
	@SuppressWarnings("unchecked")
	public <E extends LivingEntity> void startStopped(Set<Activity> active, ServerLevel level, E entity, long time) {
		for (int i = 0; i < activities.length; i++) {
			// A behavior may switch to another activity, so each group asks again
			if (active.contains(activities[i])) {
				for (var behavior : behaviors[i]) {
					if (behavior.getStatus() == Behavior.Status.STOPPED) {
						((BehaviorControl<? super E>) behavior).tryStart(level, entity, time);
					}
				}
			}
		}
	}

	@SuppressWarnings("unchecked")
	public void addRunning(List<? super B> running) {
		for (var group : behaviors) {
			for (var behavior : group) {
				if (behavior.getStatus() == Behavior.Status.RUNNING) {
					running.add((B) behavior);
				}
			}
		}
	}

	/**
	 * Ticks every running behavior.
	 *
	 * @return whether one of them is still running afterwards
	 */
	public static <E extends LivingEntity> boolean tickRunning(Iterable<BehaviorControl<? super E>> behaviors, ServerLevel level, E entity,
			long time) {
		for (var behavior : behaviors) {
			if (behavior.getStatus() == Behavior.Status.RUNNING) {
				behavior.tickOrStop(level, entity, time);
			}
		}
		for (var behavior : behaviors) {
			if (behavior.getStatus() == Behavior.Status.RUNNING) {
				return true;
			}
		}
		return false;
	}
}
