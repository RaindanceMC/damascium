package de.raindancer118.damascium;

import java.io.Serializable;
import java.lang.invoke.SerializedLambda;
import java.lang.reflect.Method;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;
import java.util.function.Predicate;
import org.objectweb.asm.Type;
import org.objectweb.asm.tree.AbstractInsnNode;
import org.objectweb.asm.tree.ClassNode;
import org.objectweb.asm.tree.FieldInsnNode;
import org.objectweb.asm.tree.MethodInsnNode;
import org.objectweb.asm.tree.MethodNode;
import org.objectweb.asm.tree.TypeInsnNode;
import org.slf4j.LoggerFactory;
import org.spongepowered.asm.mixin.transformer.meta.MixinMerged;

/** What other mods have built into a class. Many shortcuts are only right as long as nobody changes what they leave out. */
public final class Foreign {
	/** Damascium knows what it does itself, and the Fabric API only passes on questions. */
	private static final List<String> FAMILIAR = List.of("de.raindancer118.damascium.", "net.fabricmc.fabric.");
	private static final String MARK = Type.getDescriptor(MixinMerged.class);
	/** MixinExtras builds these in after everybody has looked. */
	private static final String LATE = "wrap";
	/** What is known about the classes that Damascium changes as well. */
	private static final Map<String, List<Change>> CHANGES = new ConcurrentHashMap<>();

	/**
	 * A method in which another mod has a say.
	 *
	 * @param names its own and those of all handlers in it
	 */
	record Change(Set<String> names, String mixin) {
		boolean isIn(String method) {
			return names.contains(method) || names.stream().anyMatch(name -> name.endsWith("$" + method));
		}
	}

	private Foreign() {
	}

	/** From here on {@link #look} loads no class, which could freeze the start. See docs/proof/start.md, theorem 3. */
	public static void prepare() {
		new Change(Set.of(), "");
	}

	/** Takes a look at a class that has all its mixins. */
	public static void look(ClassNode type) {
		CHANGES.put(type.name.replace('/', '.'), changes(type));
	}

	static List<Change> changes(ClassNode type) {
		var foreign = new HashMap<String, String>();
		for (var method : type.methods) {
			var mixin = mixin(method);
			if (mixin != null && isForeign(mixin)) {
				foreign.put(method.name + method.desc, mixin);
			}
		}
		if (foreign.isEmpty()) {
			return List.of();
		}
		var late = new HashMap<>(foreign);
		late.keySet().removeIf(handler -> !handler.startsWith(LATE));
		for (var method : type.methods) {
			for (var instruction : method.instructions) {
				if (instruction instanceof MethodInsnNode call && call.owner.equals(type.name)) {
					late.remove(call.name + call.desc);
				}
			}
		}
		var changes = new ArrayList<Change>();
		for (var method : type.methods) {
			var names = new HashSet<>(Set.of(method.name));
			String mixin = foreign.get(method.name + method.desc);
			for (var instruction : method.instructions) {
				if (instruction instanceof MethodInsnNode call && call.owner.equals(type.name)) {
					names.add(call.name);
					mixin = foreign.getOrDefault(call.name + call.desc, mixin);
				}
			}
			for (var handler : late.entrySet()) {
				var call = handler.getKey();
				if (mixin == null && mayGetInto(method, Type.getReturnType(call.substring(call.indexOf('('))))) {
					mixin = handler.getValue();
				}
			}
			if (mixin != null) {
				changes.add(new Change(names, mixin));
			}
		}
		return changes;
	}

	/** @param result what the handler returns, which is what the wrapped thing returned */
	private static boolean mayGetInto(MethodNode method, Type result) {
		if (Type.getReturnType(method.desc).equals(result)) {
			return true;
		}
		for (AbstractInsnNode instruction : method.instructions) {
			if (instruction instanceof FieldInsnNode || instruction instanceof TypeInsnNode
				|| instruction instanceof MethodInsnNode call && Type.getReturnType(call.desc).equals(result)) {
				return true;
			}
		}
		return false;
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
		change.ifPresent(any -> LoggerFactory.getLogger("Damascium").info("{} changes {} in {}, so there it stays the usual way", any.mixin, method, type.getSimpleName()));
		return change.isPresent();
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
