package de.raindancer118.damascium.start;

import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.util.Arrays;
import java.util.Collection;
import java.util.List;
import org.objectweb.asm.ClassReader;
import org.objectweb.asm.Opcodes;
import org.objectweb.asm.tree.AbstractInsnNode;
import org.objectweb.asm.tree.ClassNode;

/**
 * Finds mods that run code of their own while Mixin changes a class. If that code loads a class that a helper of {@link ClassList} is just
 * loading, both wait for each other forever. Theorem 3 of docs/proof/start.md.
 */
public final class TransformerGuests {
	/** The files of a mod. */
	public interface Files {
		/** @throws IOException also if there is no such file */
		byte[] read(String path) throws IOException;
	}

	/** The keys in a config that name code. Everything else is data, or runs before the game begins. */
	private static final List<String> CODE_KEYS = List.of("refmapWrapper", "parent");
	private static final List<String> INJECTOR_CODE_KEYS = List.of("injectionPoints", "dynamicSelectors");
	/** Damascium's own plugin looks at finished classes. Everything that it needs for that is loaded before the game begins. */
	private static final String OWN_PLUGIN = "de.raindancer118.damascium.mixin.Choice";
	/** The parameters of the two methods that Mixin calls while it changes a class. */
	private static final String APPLY_DESCRIPTOR = "(Ljava/lang/String;Lorg/objectweb/asm/tree/ClassNode;Ljava/lang/String;Lorg/spongepowered/asm/mixin/extensibility/IMixinInfo;)V";

	private TransformerGuests() {}

	/**
	 * @param configs the names of the Mixin configs of the mod
	 * @return true as well if anything cannot be read
	 */
	public static boolean mayLoadClasses(Collection<String> configs, Files mod) {
		try {
			for (var name : configs) {
				if (mayLoadClasses(JsonParser.parseString(new String(mod.read(name), StandardCharsets.UTF_8)).getAsJsonObject(), mod)) {
					return true;
				}
			}
			return false;
		} catch (IOException | RuntimeException unreadable) {
			return true;
		}
	}

	private static boolean mayLoadClasses(JsonObject config, Files mod) throws IOException {
		if (hasAny(config, CODE_KEYS) || config.has("injectors") && hasAny(config.getAsJsonObject("injectors"), INJECTOR_CODE_KEYS)) {
			return true;
		}
		if (!config.has("plugin")) {
			return false;
		}
		var plugin = config.get("plugin").getAsString();
		return !plugin.equals(OWN_PLUGIN) && !isIdle(mod.read(plugin.replace('.', '/') + ".class"));
	}

	private static boolean hasAny(JsonObject config, List<String> keys) {
		return keys.stream().anyMatch(config::has);
	}

	/** @return whether the plugin does nothing in the only two methods that Mixin calls while it changes a class */
	private static boolean isIdle(byte[] plugin) {
		var type = new ClassNode();
		new ClassReader(plugin).accept(type, ClassReader.SKIP_DEBUG | ClassReader.SKIP_FRAMES);
		return isIdle(type, "preApply") && isIdle(type, "postApply");
	}

	/** @return false as well if the method comes from a class above */
	private static boolean isIdle(ClassNode type, String name) {
		for (var method : type.methods) {
			if (method.name.equals(name) && method.desc.equals(APPLY_DESCRIPTOR)) {
				// Labels have no code, and their number is negative
				var opcodes = Arrays.stream(method.instructions.toArray()).mapToInt(AbstractInsnNode::getOpcode).filter(code -> code >= 0)
						.toArray();
				return Arrays.equals(opcodes, new int[] {Opcodes.RETURN});
			}
		}
		return false;
	}
}
