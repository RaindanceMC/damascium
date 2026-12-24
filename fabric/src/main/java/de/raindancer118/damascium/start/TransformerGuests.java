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
 * Finds mods that run code of their own while Mixin changes a class. If that loads a class one of the helpers of {@link ClassList} is just
 * loading,
 * both wait for each other forever. docs/proof/start.md, theorem 3.
 */
public final class TransformerGuests {
	/** Everything else in a config is data, or runs before the game begins. */
	private static final List<String> OWN_CODE = List.of("refmapWrapper", "parent");
	private static final List<String> OWN_INJECTORS = List.of("injectionPoints", "dynamicSelectors");
	/** Damascium looks at finished classes itself. Everything that needs is loaded before the game begins. */
	private static final String OWN = "de.raindancer118.damascium.mixin.Choice";
	private static final String WHILE_APPLYING = "(Ljava/lang/String;Lorg/objectweb/asm/tree/ClassNode;Ljava/lang/String;Lorg/spongepowered/asm/mixin/extensibility/IMixinInfo;)V";

	private TransformerGuests() {}

	/** The files of a mod. */
	public interface Files {
		/** @throws IOException also if there is no such file */
		byte[] read(String path) throws IOException;
	}

	/** @return true as well if anything cannot be read */
	public static boolean mayLoadClasses(Collection<String> configs, Files mod) {
		try {
			for (var name : configs) {
				var config = JsonParser.parseString(new String(mod.read(name), StandardCharsets.UTF_8)).getAsJsonObject();
				if (hasAny(config, OWN_CODE) || config.has("injectors") && hasAny(config.getAsJsonObject("injectors"), OWN_INJECTORS)) {
					return true;
				}
				if (config.has("plugin")) {
					var plugin = config.get("plugin").getAsString();
					if (!plugin.equals(OWN) && !isIdle(mod.read(plugin.replace('.', '/') + ".class"))) {
						return true;
					}
				}
			}
			return false;
		} catch (IOException | RuntimeException unreadable) {
			return true;
		}
	}

	private static boolean hasAny(JsonObject config, List<String> keys) {
		return keys.stream().anyMatch(config::has);
	}

	/** Whether the plugin does nothing in the only two methods Mixin calls while it changes a class. */
	private static boolean isIdle(byte[] plugin) {
		var type = new ClassNode();
		new ClassReader(plugin).accept(type, ClassReader.SKIP_DEBUG | ClassReader.SKIP_FRAMES);
		return isIdle(type, "preApply") && isIdle(type, "postApply");
	}

	/** False as well if the method comes from a class above. */
	private static boolean isIdle(ClassNode type, String name) {
		for (var method : type.methods) {
			if (method.name.equals(name) && method.desc.equals(WHILE_APPLYING)) {
				// Labels have no code
				var codes = Arrays.stream(method.instructions.toArray()).mapToInt(AbstractInsnNode::getOpcode).filter(code -> code >= 0)
						.toArray();
				return Arrays.equals(codes, new int[] {Opcodes.RETURN});
			}
		}
		return false;
	}
}
