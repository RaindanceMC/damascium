package de.raindancer118.damascium.world;

import java.io.Serializable;
import java.lang.invoke.SerializedLambda;
import java.util.function.BiPredicate;
import java.util.function.Predicate;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.boss.enderdragon.EnderDragon;

/**
 * Hardly any entity stops others like a block does. Which ones may is decided by their class: only those that answer
 * Entity.canBeCollidedWith themselves. After Lithium's entity class groups (LGPL-3.0, CaffeineMC).
 */
public final class Solids {
	private interface Asked extends Predicate<Entity>, Serializable {
	}

	private interface Asking extends BiPredicate<Entity, Entity>, Serializable {
	}

	private static final String IS_SOLID = name((Asked) Entity::canBeCollidedWith);
	private static final String MEETS_SOLID = name((Asking) Entity::canCollideWith);

	/** The dragon brings its parts along, which are entities of their own. */
	private static final ClassValue<Boolean> SOLID = new ClassValue<>() {
		@Override
		protected Boolean computeValue(Class<?> type) {
			return EnderDragon.class.isAssignableFrom(type) || answersItself(type, IS_SOLID);
		}
	};
	private static final ClassValue<Boolean> CHOOSES = new ClassValue<>() {
		@Override
		protected Boolean computeValue(Class<?> type) {
			return answersItself(type, MEETS_SOLID, Entity.class);
		}
	};

	private Solids() {
	}

	/** @return true if others may collide with this entity */
	public static boolean isSolid(Object entity) {
		return SOLID.get(entity.getClass());
	}

	/** @return true if this entity has its own opinion about what it collides with */
	public static boolean chooses(Entity entity) {
		return CHOOSES.get(entity.getClass());
	}

	private static boolean answersItself(Class<?> type, String name, Class<?>... parameters) {
		try {
			return type.getMethod(name, parameters).getDeclaringClass() != Entity.class;
		} catch (NoSuchMethodException | LinkageError unknown) {
			return true;
		}
	}

	/** Methods are called differently in development and in the game, but the compiler and the remapper know. */
	private static String name(Serializable reference) {
		try {
			var write = reference.getClass().getDeclaredMethod("writeReplace");
			write.setAccessible(true);
			return ((SerializedLambda) write.invoke(reference)).getImplMethodName();
		} catch (ReflectiveOperationException impossible) {
			throw new IllegalStateException(impossible);
		}
	}
}
