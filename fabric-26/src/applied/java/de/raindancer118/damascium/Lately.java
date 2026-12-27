package de.raindancer118.damascium;

import com.google.common.collect.ImmutableList;
import com.mojang.datafixers.util.Pair;
import java.util.Set;
import net.minecraft.client.Camera;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.GameRenderer;
import net.minecraft.client.renderer.blockentity.BlockEntityRenderDispatcher;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.ai.Brain;
import net.minecraft.world.entity.ai.behavior.BehaviorControl;
import net.minecraft.world.entity.schedule.Activity;
import net.minecraft.world.level.chunk.LevelChunkSection;
import net.minecraft.world.phys.Vec3;

/** What tests take from the game, which has it in another shape before 26.1. */
public final class Lately {
	private Lately() {}

	/** One that can tick, still on the ground. */
	public static Camera watching(Entity entity) {
		var renderer = Bare.make(GameRenderer.class);
		Bare.put(renderer, GameRenderer.class, "mainCamera", Bare.make(Camera.class));
		var game = Bare.make(Minecraft.class);
		Bare.put(game, Minecraft.class, "gameRenderer", renderer);
		var camera = Bare.make(Camera.class);
		Bare.put(camera, Camera.class, "minecraft", game);
		Bare.put(camera, Camera.class, "entity", entity);
		return camera;
	}

	public static void look(BlockEntityRenderDispatcher dispatcher, Vec3 camera) {
		dispatcher.prepare(camera);
	}

	static Brain<LivingEntity> brain() {
		return new Brain<>();
	}

	static void add(Brain<LivingEntity> brain, Activity activity, int priority, BehaviorControl<LivingEntity> behavior) {
		brain.addActivity(activity, ImmutableList.of(Pair.of(priority, behavior)), Set.of(), Set.of());
	}

	public static boolean hasFluid(LevelChunkSection section) {
		return section.hasFluid();
	}
}
