package de.raindancer118.damascium.shading;

import java.lang.reflect.Field;
import sun.misc.Unsafe;

/** For what only the test wants to see. */
final class Reach {
	private Reach() {}

	static Field field(Class<?> owner, String name) {
		try {
			var field = owner.getDeclaredField(name);
			field.setAccessible(true);
			return field;
		} catch (NoSuchFieldException broken) {
			throw new AssertionError(broken);
		}
	}

	static Object into(Object owner, String name) {
		try {
			return field(owner.getClass(), name).get(owner);
		} catch (IllegalAccessException broken) {
			throw new AssertionError(broken);
		}
	}

	/** @return one whose constructor nobody called, so all fields are empty */
	static <T> T make(Class<T> type) {
		try {
			return type.cast(((Unsafe) field(Unsafe.class, "theUnsafe").get(null)).allocateInstance(type));
		} catch (ReflectiveOperationException broken) {
			throw new AssertionError(broken);
		}
	}

	static void call(Object owner, String name) {
		try {
			var method = owner.getClass().getDeclaredMethod(name);
			method.setAccessible(true);
			method.invoke(owner);
		} catch (ReflectiveOperationException broken) {
			throw new AssertionError(broken);
		}
	}
}
