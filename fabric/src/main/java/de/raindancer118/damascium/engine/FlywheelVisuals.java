package de.raindancer118.damascium.engine;

import de.raindancer118.damascium.platform.Platform;
import java.lang.invoke.MethodHandle;
import java.lang.invoke.MethodHandles;
import net.minecraft.world.level.block.entity.BlockEntity;
import org.slf4j.LoggerFactory;

/**
 * Flywheel, with which Create draws, shows many block entities itself. It waits for Minecraft's chunk builder to come across them, so it
 * has to hear of them here as well.
 */
public final class FlywheelVisuals {
	/** Asks in the way made for other mods. null without Flywheel. */
	private static final MethodHandle TAKE = Platform.isLoaded("flywheel") ? find("tryAddBlockEntity") : null;
	/** What Flywheel would draw something with, or null. */
	private static final MethodHandle VISUALIZER = Platform.isLoaded("flywheel") ? find("getVisualizer") : null;

	private FlywheelVisuals() {}

	private static MethodHandle find(String question) {
		try {
			var helper = Class.forName("dev.engine_room.flywheel.lib.visualization.VisualizationHelper");
			for (var method : helper.getMethods()) {
				if (method.getName().equals(question) && method.getParameterCount() == 1 && method.getParameterTypes()[0] == BlockEntity.class) {
					return MethodHandles.publicLookup().unreflect(method);
				}
			}
			throw new NoSuchMethodException(question);
		} catch (ReflectiveOperationException other) {
			LoggerFactory.getLogger("Damascium").warn("This Flywheel is unknown, some of its things may be drawn twice", other);
			return null;
		}
	}

	/** @return true if Flywheel shows the block entity and nobody else has to */
	static boolean take(BlockEntity blockEntity) {
		return TAKE != null && (boolean) ask(TAKE, blockEntity);
	}

	/** @return true if Flywheel would show the block entity or a part of it, whether it draws at the moment or not */
	public static boolean knows(BlockEntity blockEntity) {
		return VISUALIZER != null && ask(VISUALIZER, blockEntity) != null;
	}

	private static Object ask(MethodHandle question, BlockEntity blockEntity) {
		try {
			return question.invoke(blockEntity);
		} catch (RuntimeException | Error failure) {
			throw failure;
		} catch (Throwable impossible) {
			throw new IllegalStateException(impossible);
		}
	}
}
