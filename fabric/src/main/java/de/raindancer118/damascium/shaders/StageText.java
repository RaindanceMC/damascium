package de.raindancer118.damascium.shaders;

import java.util.Collection;
import java.util.List;
import java.util.Set;

/**
 * Writes a translated stage down as GLSL. What the translation adds stands around the main() of the pack, which is then called iris_main().
 *
 * @param invariant whether another program has to come to exactly the same positions
 * @param repeated whether main calls iris_main() itself, maybe more than once
 * @param prologue runs before the main() of the pack
 * @param alphaTest runs at the end of the main() of the pack
 * @param epilogue runs behind the main() of the pack
 */
record StageText(Stage stage, int version, boolean invariant, Collection<String> extensions, Declarations declarations, boolean repeated,
		List<Token> prologue, List<Token> main, List<Token> alphaTest, List<Token> epilogue) {
	/** Their functions are part of the language by now, and strict drivers do not know the old names. */
	private static final Set<String> OLD_EXTENSIONS = Set.of("GL_EXT_gpu_shader4", "GL_ARB_shader_texture_lod",
			"GL_EXT_shader_texture_lod");

	/** @param depthOnly turns the outputs into variables that nobody reads */
	String print(boolean depthOnly) {
		var out = new StringBuilder(1 << 14).append("#version ").append(version).append(" core\n");
		if (invariant) {
			out.append("#pragma STDGL invariant(all)\n");
		}
		for (var extension : extensions) {
			if (!OLD_EXTENSIONS.contains(extension.split("[ :]")[0])) {
				out.append("#extension ").append(extension).append('\n');
			}
		}
		if (invariant && stage != Stage.CONTROL) {
			// For Mesa the pragma does not cover what is built in. NVIDIA only takes this in front of the first use
			out.append("invariant gl_Position;\n");
		}
		// A geometry shader works per vertex that it emits, there is nothing to do around its main()
		boolean wrapped = repeated || stage != Stage.GEOMETRY && !(prologue.isEmpty() && epilogue.isEmpty());
		for (var item : declarations.neededInOrder()) {
			print(out, item, wrapped, depthOnly);
		}
		if (stage == Stage.GEOMETRY) {
			out.append("\nvoid iris_EmitVertex() {");
			print(out, prologue);
			print(out, epilogue);
			out.append(" EmitVertex(); }");
		} else if (wrapped) {
			out.append("\nvoid main() {");
			print(out, prologue);
			print(out, main);
			print(out, epilogue);
			out.append(" }");
		}
		return out.append('\n').toString();
	}

	private void print(StringBuilder out, Item item, boolean wrapped, boolean depthOnly) {
		boolean isMain = item.kind() == Item.Kind.FUNCTION && item.name().equals("main");
		out.append('\n');
		print(out, depthOnly && item.isOutput() ? List.of() : item.qualifiers());
		print(out, item.type());
		if (item.name() != null) {
			out.append(' ').append(isMain && wrapped ? "iris_main" : item.name());
		}
		if (isMain) {
			printMain(out, item.rest());
		} else {
			print(out, item.rest());
		}
		if (item.kind() != Item.Kind.FUNCTION) {
			out.append(';');
		}
	}

	private void printMain(StringBuilder out, List<Token> code) {
		int open = Item.close(code, 0) + 1;
		Token.print(out, code, 0, open + 1);
		if (repeated) {
			for (var attribute : declarations.neededAttributes()) {
				out.append(' ').append(attribute.name());
				print(out, attribute.rest());
				out.append(';');
			}
		}
		Token.print(out, code, open + 1, code.size() - 1);
		print(out, alphaTest);
		out.append(" }");
	}

	private static void print(StringBuilder out, List<Token> tokens) {
		Token.print(out, tokens, 0, tokens.size());
	}
}
