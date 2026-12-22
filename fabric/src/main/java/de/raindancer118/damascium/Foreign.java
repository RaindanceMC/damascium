package de.raindancer118.damascium;

import java.lang.reflect.Method;
import java.util.Arrays;
import java.util.List;
import java.util.function.Predicate;
import org.spongepowered.asm.mixin.transformer.meta.MixinMerged;

/** What other mods have built into a class. Many shortcuts are only right as long as nobody changes what they leave out. */
public final class Foreign {
	/** Damascium knows what it does itself, and the Fabric API only passes on questions. */
	private static final List<String> FAMILIAR = List.of("de.raindancer118.damascium.", "net.fabricmc.fabric.");

	private Foreign() {
	}

	/** @return true if another mod brought a method like this, or if there is no way to tell */
	public static boolean isIn(Class<?> type, Predicate<Method> like) {
		try {
			return Arrays.stream(type.getDeclaredMethods()).anyMatch(method -> isForeign(method) && like.test(method));
		} catch (LinkageError incomplete) {
			return true;
		}
	}

	public static boolean isIn(Class<?> type) {
		return isIn(type, method -> true);
	}

	private static boolean isForeign(Method method) {
		var merged = method.getAnnotation(MixinMerged.class);
		return merged != null && FAMILIAR.stream().noneMatch(merged.mixin()::startsWith);
	}
}
