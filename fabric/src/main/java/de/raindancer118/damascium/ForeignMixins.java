package de.raindancer118.damascium;

import java.io.Serializable;
import java.lang.invoke.SerializedLambda;
import java.lang.reflect.Method;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;
import java.util.function.Predicate;
import org.objectweb.asm.Handle;
import org.objectweb.asm.Opcodes;
import org.objectweb.asm.Type;
import org.objectweb.asm.tree.ClassNode;
import org.objectweb.asm.tree.InvokeDynamicInsnNode;
import org.objectweb.asm.tree.MethodInsnNode;
import org.objectweb.asm.tree.MethodNode;
import org.slf4j.LoggerFactory;
import org.spongepowered.asm.mixin.MixinEnvironment;
import org.spongepowered.asm.mixin.transformer.ext.Extensions;
import org.spongepowered.asm.mixin.transformer.ext.IExtension;
import org.spongepowered.asm.mixin.transformer.ext.ITargetClassContext;
import org.spongepowered.asm.mixin.transformer.meta.MixinMerged;

/** What other mods have built into a class. Many shortcuts are only right as long as nobody changes what they leave out. */
public final class ForeignMixins {
	/** Damascium knows what it does itself, and the Fabric API only passes on questions. */
	private static final List<String> FAMILIAR = List.of("de.raindancer118.damascium.", "net.fabricmc.fabric.");
	private static final String MARK = Type.getDescriptor(MixinMerged.class);
	/** Classes that Damascium changes as well, until they are finished. */
	private static final Set<String> AWAITED = ConcurrentHashMap.newKeySet();
	/** What is known about those that are. */
	private static final Map<String, List<Change>> CHANGES = new ConcurrentHashMap<>();

	/**
	 * A method in which another mod has a say.
	 *
	 * @param handlers those of ours in it
	 */
	record Change(String name, Set<String> handlers, String mixin) {
		boolean isIn(String method) {
			return name.equals(method) || handlers.stream().anyMatch(handler -> handler.equals(method) || handler.endsWith("$" + method));
		}
	}

	/** Plugins see a class too early: MixinExtras builds half of what it has into it after them. */
	private static final class Finished implements IExtension {
		@Override
		public boolean checkActive(MixinEnvironment environment) {
			return true;
		}

		@Override
		public void preApply(ITargetClassContext context) {}

		@Override
		public void postApply(ITargetClassContext context) {}

		@Override
		public void export(MixinEnvironment environment, String name, boolean force, ClassNode type) {
			if (AWAITED.remove(type.name)) {
				CHANGES.put(type.name.replace('/', '.'), changes(type));
			}
		}
	}

	private ForeignMixins() {}

	/** From here on nothing in this class loads another one, which could freeze the start. See docs/proof/start.md, theorem 3. */
	public static void prepare(Extensions extensions) {
		// Only to have the class loaded
		new Change("", Set.of(), "");
		extensions.add(new Finished());
	}

	/** @param type in which all mixins of Damascium may be now, but not those of all the others */
	public static void await(ClassNode type) {
		AWAITED.add(type.name);
	}

	static List<Change> changes(ClassNode type) {
		var merged = new HashMap<String, String>();
		for (var method : type.methods) {
			var mixin = mixin(method);
			if (mixin != null) {
				merged.put(method.name + method.desc, mixin);
			}
		}
		if (merged.values().stream().noneMatch(ForeignMixins::isForeign)) {
			return List.of();
		}
		var changes = new ArrayList<Change>();
		parts(type).forEach((method, parts) -> {
			var own = new HashSet<String>();
			String foreign = null;
			for (var part : parts) {
				var mixin = merged.get(part);
				if (mixin != null && isForeign(mixin)) {
					foreign = mixin;
				} else if (mixin != null) {
					own.add(name(part));
				}
			}
			if (foreign != null) {
				changes.add(new Change(name(method), own, foreign));
			}
		});
		return changes;
	}

	private static String name(String method) {
		return method.substring(0, method.indexOf('('));
	}

	/**
	 * @return each method with itself and all methods of the same class that it calls or hands to somebody. The compiler and MixinExtras
	 * move pieces of a method into others, what is in there counts as well.
	 */
	private static Map<String, Set<String>> parts(ClassNode type) {
		var all = new LinkedHashMap<String, Set<String>>();
		for (var method : type.methods) {
			all.put(method.name + method.desc, mentioned(type, method));
		}
		boolean grows;
		do {
			grows = false;
			for (var parts : all.values()) {
				for (var part : List.copyOf(parts)) {
					if (part.startsWith("lambda$") || part.contains("mixinextras$")) {
						grows |= parts.addAll(all.getOrDefault(part, Set.of()));
					}
				}
			}
		} while (grows);
		return all;
	}

	private static Set<String> mentioned(ClassNode type, MethodNode method) {
		var mentioned = new LinkedHashSet<>(Set.of(method.name + method.desc));
		for (var instruction : method.instructions) {
			if (instruction instanceof MethodInsnNode call && call.owner.equals(type.name)) {
				mentioned.add(call.name + call.desc);
			} else if (instruction instanceof InvokeDynamicInsnNode made) {
				for (var argument : made.bsmArgs) {
					if (argument instanceof Handle handle && handle.getOwner().equals(type.name)
							&& handle.getTag() >= Opcodes.H_INVOKEVIRTUAL) {
						mentioned.add(handle.getName() + handle.getDesc());
					}
				}
			}
		}
		return mentioned;
	}

	/** @return the mixin a method is from, or null if it has always been there */
	private static String mixin(MethodNode method) {
		if (method.visibleAnnotations != null) {
			for (var annotation : method.visibleAnnotations) {
				if (annotation.desc.equals(MARK)) {
					int at = annotation.values.indexOf("mixin");
					return at < 0 ? "" : (String) annotation.values.get(at + 1);
				}
			}
		}
		return null;
	}

	/**
	 * Only for classes that Damascium has a mixin for.
	 *
	 * @param method the name of one, or of a handler of ours that sits in it
	 * @return true if another mod changes what the method does, or if there is no way to tell
	 */
	public static boolean isChanged(Class<?> type, String method) {
		var changes = CHANGES.get(type.getName());
		if (changes == null) {
			return true;
		}
		var change = changes.stream().filter(any -> any.isIn(method)).findFirst();
		change.ifPresent(any -> LoggerFactory.getLogger("Damascium").info("{} changes {} in {}, so there it stays the usual way", any.mixin,
				method, type.getSimpleName()));
		return change.isPresent();
	}

	/**
	 * For methods that are private, and have to stay that way: whoever replaces one that somebody else has opened ends the start.
	 *
	 * @param parameters all of the method, in their order
	 * @return true if another mod changes what a method with these does, or if there is no way to tell
	 */
	public static boolean isChanged(Class<?> type, Class<?>... parameters) {
		var names = Arrays.stream(type.getDeclaredMethods()).filter(method -> Arrays.equals(method.getParameterTypes(), parameters))
				.map(Method::getName).toList();
		return names.isEmpty() || names.stream().anyMatch(name -> isChanged(type, name));
	}

	/** Methods are called differently in development and in the game, but the compiler and the remapper know. */
	public static String name(Serializable reference) {
		try {
			var write = reference.getClass().getDeclaredMethod("writeReplace");
			write.setAccessible(true);
			return ((SerializedLambda) write.invoke(reference)).getImplMethodName();
		} catch (ReflectiveOperationException impossible) {
			throw new IllegalStateException(impossible);
		}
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
		return merged != null && isForeign(merged.mixin());
	}

	private static boolean isForeign(String mixin) {
		return FAMILIAR.stream().noneMatch(mixin::startsWith);
	}
}
