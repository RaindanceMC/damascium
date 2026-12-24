package de.raindancer118.damascium.world;

import de.raindancer118.damascium.ForeignMixins;
import java.io.Serializable;
import java.util.function.BiPredicate;
import java.util.function.Predicate;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.boss.enderdragon.EnderDragon;

/**
 * Decides by the class of an entity whether others may collide with it. Hardly any entity stops others like a block does: only classes that
 * override {@link Entity#canBeCollidedWith} can. Lemma "solid entities" of docs/proof/world.md. After the entity class groups of Lithium
 * (LGPL-3.0, CaffeineMC).
 */
public final class SolidEntities {
	/** Only there to get the name of a method, which differs between the loaders. */
	private interface CanBeCollidedWith extends Predicate<Entity>, Serializable {}

	/** Like {@link CanBeCollidedWith}. */
	private interface CanCollideWith extends BiPredicate<Entity, Entity>, Serializable {}

	private static final String CAN_BE_COLLIDED_WITH = ForeignMixins.name((CanBeCollidedWith) Entity::canBeCollidedWith);
	private static final String CAN_COLLIDE_WITH = ForeignMixins.name((CanCollideWith) Entity::canCollideWith);
	/** Whether another mod changes these methods in {@link Entity}, and with it the answers of all classes. */
	private static final boolean ALL_SOLID = ForeignMixins.isChanged(Entity.class, CAN_BE_COLLIDED_WITH);
	private static final boolean ALL_HAVE_OWN_RULE = ForeignMixins.isChanged(Entity.class, CAN_COLLIDE_WITH);

	private static final ClassValue<Boolean> IS_SOLID = new ClassValue<>() {
		@Override
		protected Boolean computeValue(Class<?> type) {
			// The dragon brings its parts along, which are entities of their own
			return ALL_SOLID || EnderDragon.class.isAssignableFrom(type) || overrides(type, CAN_BE_COLLIDED_WITH);
		}
	};
	private static final ClassValue<Boolean> HAS_OWN_RULE = new ClassValue<>() {
		@Override
		protected Boolean computeValue(Class<?> type) {
			return ALL_HAVE_OWN_RULE || overrides(type, CAN_COLLIDE_WITH, Entity.class);
		}
	};

	private SolidEntities() {}

	/** @return true if others may collide with this entity */
	public static boolean isSolid(Object entity) {
		return IS_SOLID.get(entity.getClass());
	}

	/** @return true if this entity decides itself what it collides with */
	public static boolean hasOwnRule(Entity entity) {
		return HAS_OWN_RULE.get(entity.getClass());
	}

	private static boolean overrides(Class<?> type, String method, Class<?>... parameters) {
		try {
			return type.getMethod(method, parameters).getDeclaringClass() != Entity.class;
		} catch (NoSuchMethodException | LinkageError unknown) {
			return true;
		}
	}
}
