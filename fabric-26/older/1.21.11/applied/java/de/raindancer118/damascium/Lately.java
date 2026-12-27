package de.raindancer118.damascium;

import com.google.common.collect.ImmutableList;
import com.mojang.datafixers.util.Pair;
import java.util.List;
import java.util.Set;
import java.util.stream.IntStream;
import net.minecraft.client.Camera;
import net.minecraft.client.renderer.blockentity.BlockEntityRenderDispatcher;
import net.minecraft.world.attribute.EnvironmentAttributeProbe;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.ai.Brain;
import net.minecraft.world.entity.ai.behavior.BehaviorControl;
import net.minecraft.world.entity.schedule.Activity;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.chunk.LevelChunkSection;
import net.minecraft.world.phys.Vec3;

/** What tests take from the game, which has it in another shape before 26.1. */
public final class Lately {
	private Lately() {}

	public static Camera camera(Vec3 at) {
		var camera = Bare.make(Camera.class);
		Bare.put(camera, Camera.class, "position", at);
		return camera;
	}

	/** One that can tick, still on the ground, without asking the biomes around it. */
	public static Camera watching(Entity entity) {
		var camera = Bare.make(Camera.class);
		Bare.put(camera, Camera.class, "entity", entity);
		Bare.put(camera, Camera.class, "attributeProbe", new EnvironmentAttributeProbe() {
			@Override
			public void tick(Level level, Vec3 position) {}
		});
		return camera;
	}

	public static void look(BlockEntityRenderDispatcher dispatcher, Vec3 camera) {
		dispatcher.prepare(camera(camera));
	}

	static Brain<LivingEntity> brain() {
		return new Brain<>(List.of(), List.of(), ImmutableList.of(), () -> null);
	}

	/** Not all ways lead through addActivity there. */
	static void add(Brain<LivingEntity> brain, Activity activity, int priority, BehaviorControl<LivingEntity> behavior) {
		brain.addActivityWithConditions(activity, ImmutableList.of(Pair.of(priority, behavior)), Set.of());
	}

	/** Sections do not count them yet. */
	public static boolean hasFluid(LevelChunkSection section) {
		return IntStream.range(0, 4096).anyMatch(i -> !section.getFluidState(i & 15, i >> 8, i >> 4 & 15).isEmpty());
	}
}
