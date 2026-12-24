package de.raindancer118.damascium.shading;

import static org.lwjgl.opengl.GL45C.*;

import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.blaze3d.vertex.VertexBuffer;
import de.raindancer118.damascium.shaders.AlphaTest;
import de.raindancer118.damascium.shaders.Inputs;
import de.raindancer118.damascium.shaders.Program;
import de.raindancer118.damascium.shaders.RenderStage;
import java.util.EnumSet;
import java.util.HashMap;
import java.util.HashSet;
import java.util.IdentityHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.stream.Stream;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.ShaderInstance;
import org.joml.Matrix4f;

/** Draws what Minecraft draws, but with the programs of a pack */
final class Draws {
	private record Key(Program program, AlphaTest test, String inputs, boolean shadow) {}

	/** What was found out about a shader of the game, so that no draw compares names again */
	private static final class Known {
		final boolean isOutline;
		/** Whether its letters have a single channel */
		final boolean isGray;
		final boolean isParticle;
		/** By stage, with the shadow behind the picture. Null for those that stay Minecraft's. */
		private final ProgramVariant[] variants = new ProgramVariant[LATE_PARTICLES + 1];
		private final boolean[] isChosen = new boolean[LATE_PARTICLES + 1];

		Known(String name) {
			isOutline = name.equals("rendertype_outline");
			isGray = name.startsWith("rendertype_text_intensity");
			isParticle = name.equals("particle");
		}
	}

	private static final int STAGES = RenderStage.values().length;
	/** Behind all stages, for the picture and for the shadow */
	private static final int LATE_PARTICLES = STAGES * 2;
	/** One for each kind of thing that makes a difference to {@link Substitutes} */
	private static final RenderStage[] KINDS = {RenderStage.SKY, RenderStage.ENTITIES, RenderStage.BLOCK_ENTITIES, RenderStage.HAND_SOLID,
		RenderStage.HAND_TRANSLUCENT, RenderStage.PARTICLES, RenderStage.RAIN_SNOW};
	private static final RenderStage[] SHADOW_KINDS = {RenderStage.ENTITIES, RenderStage.BLOCK_ENTITIES};

	private final Pipeline pipeline;
	private final Map<Key, ProgramVariant> variants = new HashMap<>();
	private final Map<ShaderInstance, Known> known = new IdentityHashMap<>();
	/** Whether a part of the particles comes after the deferred programs */
	private final boolean mixesParticles;
	private final Set<Integer> grayFonts = new HashSet<>();
	/** What the pack paints itself, or does without */
	private final Set<RenderStage> hidden = EnumSet.noneOf(RenderStage.class);
	private boolean isClosed;
	/** For shaders that the pack knows nothing about */
	private final Buffers.Surface before;
	private final Buffers.Surface after;

	Draws(Pipeline pipeline) {
		this.pipeline = pipeline;
		mixesParticles = pipeline.particles.equals("mixed");
		before = pipeline.colors.surface(new int[] {0}, pipeline.sidesBefore, pipeline::depth);
		after = pipeline.colors.surface(new int[] {0}, pipeline.sidesAfter, pipeline::depth);
		hide("sky", RenderStage.SKY, RenderStage.SUNSET, RenderStage.VOID);
		hide("sun", RenderStage.SUN);
		hide("moon", RenderStage.MOON);
		hide("stars", RenderStage.STARS);
		if (!pipeline.properties.weather()) {
			hidden.add(RenderStage.RAIN_SNOW);
		}
	}

	private void hide(String flag, RenderStage... stages) {
		if (!pipeline.properties.flag(flag, true)) {
			hidden.addAll(List.of(stages));
		}
	}

	/** Asks for everything that Minecraft can draw, so that nothing has to be compiled in the middle of the game. */
	void prepare(boolean shadow) {
		for (var name : Substitutes.KNOWN) {
			var shader = Minecraft.getInstance().gameRenderer.getShader(name);
			if (shader != null) {
				for (var kind : shadow ? SHADOW_KINDS : KINDS) {
					choose(shader, kind, shadow);
				}
				if (name.equals("particle") && !shadow) {
					choose(shader, Substitutes.LATE_PARTICLES, false);
				}
			}
		}
	}

	/** @return null if Minecraft's shader stays */
	private ProgramVariant choose(ShaderInstance shader, RenderStage stage, boolean shadow) {
		return choose(shader, Substitutes.of(shader.getName(), stage, shadow), shadow);
	}

	private ProgramVariant choose(ShaderInstance shader, Substitutes.Choice choice, boolean shadow) {
		var program = choice == null ? null : pipeline.dimension.program(choice.program());
		if (program == null) {
			return null;
		}
		var format = shader.getVertexFormat();
		var elements = format.getElementAttributeNames();
		boolean line = shader.getName().equals("rendertype_lines");
		boolean textured = elements.contains("UV0");
		var inputs = line ? Inputs.lines() : Sources.game(elements, format.getVertexSize() / 4, choice.bright());
		return variant(program, inputs, choice.test(), Sources.attributes(elements), textured, choice.bright() || elements.contains("UV2"),
				shadow, elements + " " + line + " " + choice.bright());
	}

	/** From now on there are no new programs. Shaders of other mods that nobody could foresee stay as they are. */
	void close() {
		isClosed = true;
	}

	/**
	 * @param key what makes the inputs differ from others
	 * @return null if it is too late for a new one
	 */
	ProgramVariant variant(Program program, Inputs inputs, AlphaTest test, List<String> attributes, boolean textured, boolean lit,
			boolean shadow, String key) {
		var full = new Key(program, test, key, shadow);
		return isClosed ? variants.get(full) : variants.computeIfAbsent(full, any -> {
			var handle = pipeline.programs.add(program.name, () -> program.translate(inputs, test), attributes,
					shader -> pipeline.units(shader, textured, lit));
			if (shadow) {
				var surface = pipeline.shadowColors.surface(program.drawBuffers, new boolean[pipeline.shadowColors.count()],
						pipeline::shadowDepth);
				return new ProgramVariant(program, handle, surface, surface);
			}
			return new ProgramVariant(program, handle, pipeline.colors.surface(program.drawBuffers, pipeline.sidesBefore, pipeline::depth),
					pipeline.colors.surface(program.drawBuffers, pipeline.sidesAfter, pipeline::depth));
		});
	}

	Stream<ProgramVariant> variants(boolean shadow) {
		return variants.entrySet().stream().filter(entry -> entry.getKey().shadow == shadow).map(Map.Entry::getValue);
	}

	/** @param translucent whether the deferred programs are done */
	void tell(BufferLeftovers leftovers, boolean translucent) {
		leftovers.draw(new int[] {0}, (translucent ? after : before).second, false);
		variants.forEach((key, variant) -> tell(pipeline, leftovers, variant, key.shadow, translucent));
	}

	static void tell(Pipeline pipeline, BufferLeftovers leftovers, ProgramVariant variant, boolean shadow, boolean translucent) {
		leftovers.read(variant.handle(), shadow || !translucent ? pipeline.sidesBefore : pipeline.sidesAfter);
		if (!shadow) {
			leftovers.draw(variant.program().drawBuffers, (translucent ? variant.after() : variant.before()).second, false);
		}
	}

	private Known known(ShaderInstance shader) {
		var found = known.get(shader);
		if (found == null) {
			found = new Known(shader.getName());
			known.put(shader, found);
		}
		return found;
	}

	private ProgramVariant find(ShaderInstance shader, Known known, RenderStage stage, boolean shadow) {
		boolean late = stage == RenderStage.PARTICLES && !shadow && mixesParticles && known.isParticle && pipeline.translucent;
		int index = late ? LATE_PARTICLES : stage.ordinal() + (shadow ? STAGES : 0);
		if (!known.isChosen[index]) {
			known.isChosen[index] = true;
			known.variants[index] = late ? choose(shader, Substitutes.LATE_PARTICLES, false) : choose(shader, stage, shadow);
		}
		return known.variants[index];
	}

	/** The game loads its shaders and letters anew, textures may get the numbers of old ones. */
	void forget() {
		known.clear();
		grayFonts.clear();
	}

	/** @return false if Minecraft has to draw it itself, the right framebuffer is bound then */
	boolean draw(VertexBuffer buffer, List<VertexMarks.Run> runs, Matrix4f view, Matrix4f projection, ShaderInstance shader) {
		var known = known(shader);
		if (known.isOutline) {
			return false;
		}
		if (hidden.contains(VertexMarks.stage)) {
			return true;
		}
		boolean shadow = pipeline.terrain.isShadow;
		if (find(shader, known, VertexMarks.stage, shadow) == null) {
			if (!shadow) {
				ScreenQuad.bind(pipeline.translucent ? after : before);
			}
			return shadow;
		}
		if (known.isGray) {
			spread(RenderSystem.getShaderTexture(0));
		}
		var world = pipeline.world;
		world.drawView = view;
		world.drawProjection = projection;
		int mode = buffer.mode.asGLMode;
		var type = buffer.getIndexType();
		glBindBufferBase(GL_SHADER_STORAGE_BUFFER, Sources.VERTICES, buffer.vertexBufferId);
		pipeline.textures.bindStorages();
		if (runs.isEmpty()) {
			runs = List.of(new VertexMarks.Run(0, VertexMarks.entity, VertexMarks.blockEntity, VertexMarks.item, VertexMarks.stage));
		}
		boolean restores = false;
		boolean leavesOut = false;
		ProgramVariant current = null;
		int next;
		for (int i = 0; i < runs.size(); i = next) {
			var run = runs.get(i);
			var variant = find(shader, known, run.stage(), shadow);
			next = i + 1;
			while (next < runs.size() && find(shader, known, runs.get(next).stage(), shadow) == variant
					&& (variant == null || !variant.handle().linked.tellsApart(run, runs.get(next)))) {
				next++;
			}
			int count = (next < runs.size() ? runs.get(next).from() : buffer.indexCount) - run.from();
			if (variant == null || count <= 0) {
				continue;
			}
			world.entity = run.entity();
			world.blockEntity = run.blockEntity();
			world.item = run.item();
			world.stage = run.stage();
			if (variant == current) {
				variant.handle().linked.useForNextRun(world.picture);
			} else {
				if (restores) {
					Blending.restore();
				}
				if (leavesOut) {
					pipeline.behind.stop();
				}
				restores = variant.use(pipeline);
				leavesOut = !shadow && pipeline.behind.start(variant, run.stage());
				current = variant;
			}
			glDrawElements(mode, count, type.asGLType, (long) run.from() * type.bytes);
		}
		if (restores) {
			Blending.restore();
		}
		if (leavesOut) {
			pipeline.behind.stop();
		}
		glUseProgram(0);
		return true;
	}

	/** Fonts with a single channel are read by packs like all the others. */
	private void spread(int texture) {
		if (grayFonts.add(texture)) {
			glTextureParameteriv(texture, GL_TEXTURE_SWIZZLE_RGBA, new int[] {GL_RED, GL_RED, GL_RED, GL_RED});
		}
	}

	void delete() {
		variants.clear();
		known.clear();
	}
}
