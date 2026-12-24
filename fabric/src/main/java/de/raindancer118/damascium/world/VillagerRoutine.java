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
 * Everything a villager may do, in the order it is considered. The brain keeps that in maps inside of maps and walks through
 * all of them three times per tick, although it never changes once the villager exists.
 */
public final class VillagerRoutine<B extends BehaviorControl<?>> {
	/** Behaviors for the same activity, which come right after each other. */
	private final Activity[] activities;
	private final BehaviorControl<?>[][] behaviors;

	public VillagerRoutine(Map<Integer, Map<Activity, Set<B>>> byPriority) {
		var activities = new ArrayList<Activity>();
		var behaviors = new ArrayList<BehaviorControl<?>[]>();
		for (var byActivity : byPriority.values()) {
			byActivity.forEach((activity, all) -> {
				activities.add(activity);
				behaviors.add(all.toArray(BehaviorControl<?>[]::new));
			});
		}
		this.activities = activities.toArray(Activity[]::new);
		this.behaviors = behaviors.toArray(BehaviorControl<?>[][]::new);
	}

	/** One behavior may switch to another activity, so each group asks anew. */
	@SuppressWarnings("unchecked")
	public <E extends LivingEntity> void start(Set<Activity> active, ServerLevel level, E entity, long time) {
		for (int i = 0; i < activities.length; i++) {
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
	 * Goes on with everything that runs, one after the other.
	 * @return whether something still does
	 */
	public static <E extends LivingEntity> boolean goOn(Iterable<BehaviorControl<? super E>> behaviors, ServerLevel level, E entity,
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
