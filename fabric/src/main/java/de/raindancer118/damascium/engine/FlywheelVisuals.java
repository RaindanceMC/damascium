package de.raindancer118.damascium.engine;

import de.raindancer118.damascium.platform.Platform;
import java.lang.invoke.MethodHandle;
import java.lang.invoke.MethodHandles;
import java.lang.invoke.MethodType;
import net.minecraft.world.level.block.entity.BlockEntity;
import org.slf4j.LoggerFactory;

/**
 * Flywheel, with which Create draws, shows many block entities itself. It waits for Minecraft's chunk builder to come across them, so it
 * has to hear of them here as well.
 */
final class FlywheelVisuals {
	/** Asks in the way made for other mods. null without Flywheel. */
	private static final MethodHandle TAKE = Platform.isLoaded("flywheel") ? find() : null;

	private FlywheelVisuals() {}

	private static MethodHandle find() {
		try {
			var helper = Class.forName("dev.engine_room.flywheel.lib.visualization.VisualizationHelper");
			return MethodHandles.publicLookup().findStatic(helper, "tryAddBlockEntity",
					MethodType.methodType(boolean.class, BlockEntity.class));
		} catch (ReflectiveOperationException other) {
			LoggerFactory.getLogger("Damascium").warn("This Flywheel is unknown, some of its things may be drawn twice", other);
			return null;
		}
	}

	/** @return true if Flywheel shows the block entity and nobody else has to */
	static boolean take(BlockEntity blockEntity) {
		if (TAKE == null) {
			return false;
		}
		try {
			return (boolean) TAKE.invokeExact(blockEntity);
		} catch (RuntimeException | Error failure) {
			throw failure;
		} catch (Throwable impossible) {
			throw new IllegalStateException(impossible);
		}
	}
}
