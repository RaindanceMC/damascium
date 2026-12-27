package de.raindancer118.damascium;

import java.lang.reflect.Modifier;
import sun.misc.Unsafe;

/** Classes that cannot be made without half of the game, for tests that only need a few of their fields. */
@SuppressWarnings("removal")
public final class Bare {
	public static final Unsafe UNSAFE;

	static {
		try {
			var field = Unsafe.class.getDeclaredField("theUnsafe");
			field.setAccessible(true);
			UNSAFE = (Unsafe) field.get(null);
		} catch (ReflectiveOperationException impossible) {
			throw new ExceptionInInitializerError(impossible);
		}
	}

	private Bare() {}

	/** @return one whose constructor nobody called, so all fields are empty */
	public static <T> T make(Class<T> type) {
		try {
			return type.cast(UNSAFE.allocateInstance(type));
		} catch (InstantiationException impossible) {
			throw new IllegalArgumentException(impossible);
		}
	}

	public static void put(Object into, Class<?> declaring, String field, Object value) {
		try {
			UNSAFE.putObject(into, UNSAFE.objectFieldOffset(declaring.getDeclaredField(field)), value);
		} catch (NoSuchFieldException impossible) {
			throw new IllegalArgumentException(impossible);
		}
	}

	/** Names are different outside of development, so the type says which field it is. The first one counts. */
	public static void put(Object into, Class<?> declaring, Class<?> kind, Object value) {
		for (var field : declaring.getDeclaredFields()) {
			if (field.getType() == kind && !Modifier.isStatic(field.getModifiers())) {
				UNSAFE.putObject(into, UNSAFE.objectFieldOffset(field), value);
				return;
			}
		}
		throw new IllegalArgumentException(declaring + " has no " + kind);
	}
}
