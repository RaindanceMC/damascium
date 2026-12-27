package de.raindancer118.damascium.engine;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.mojang.renderpearl.api.pipeline.ShaderType;
import de.raindancer118.damascium.Bare;
import java.util.Map;
import net.minecraft.client.renderer.ShaderManager;
import net.minecraft.resources.Identifier;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.EnumSource;

/** With Fabric API Minecraft finds our files by itself, but cannot read them until 26.3. */
class FoundShadersTest {
	private static Object make(Class<?> type, Object... with) throws ReflectiveOperationException {
		var constructor = type.getDeclaredConstructors()[0];
		constructor.setAccessible(true);
		return constructor.newInstance(with);
	}

	@ParameterizedTest
	@EnumSource(ShaderType.class)
	void readsThemItself(ShaderType type) throws Exception {
		var id = Identifier.fromNamespaceAndPath("damascium", "core/box");
		var name = ShaderManager.class.getName();
		var found = Map.of(make(Class.forName(name + "$ShaderSourceKey"), id, type), "#include <minecraft:projection.glsl>");
		var cache = Class.forName(name + "$CompilationCache");
		var shaders = Bare.make(ShaderManager.class);
		var field = ShaderManager.class.getDeclaredField("compilationCache");
		field.setAccessible(true);
		field.set(shaders, make(cache, shaders, make(ShaderManager.Configs.class, found, Map.of())));

		var text = shaders.getShader(id, type);
		assertFalse(text.contains("#include"), text);
		assertTrue(text.contains("void main()"), text);
	}
}
