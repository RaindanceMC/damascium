package de.raindancer118.damascium.shading;

import static org.lwjgl.opengl.GL45C.*;

import com.mojang.blaze3d.pipeline.RenderTarget;
import com.mojang.blaze3d.platform.GlStateManager;
import com.mojang.blaze3d.systems.RenderSystem;
import de.raindancer118.damascium.shaders.AlphaTest;
import de.raindancer118.damascium.shaders.Compute;
import de.raindancer118.damascium.shaders.Dimension;
import de.raindancer118.damascium.shaders.Directives;
import de.raindancer118.damascium.shaders.Feature;
import de.raindancer118.damascium.shaders.Inputs;
import de.raindancer118.damascium.shaders.PackProperties;
import de.raindancer118.damascium.shaders.Pass;
import de.raindancer118.damascium.shaders.Program;
import de.raindancer118.damascium.shaders.ProgramId;
import de.raindancer118.damascium.shaders.Shader;
import de.raindancer118.damascium.shaders.ShaderPack;
import de.raindancer118.damascium.shaders.Stage;
import de.raindancer118.damascium.shaders.TextureFormat;
import de.raindancer118.damascium.shaders.TextureStage;
import java.io.IOException;
import java.util.EnumMap;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.function.Supplier;
import java.util.function.ToIntFunction;
import java.util.stream.Stream;
import net.minecraft.client.Minecraft;
import org.joml.Matrix4f;

/**
 * Everything that a pack needs to draw one dimension.
 *
 * <p>The order of the passes and which texture each of them sees are those of Iris (IrisRenderingPipeline, CompositeRenderer,
 * ShadowRenderer, IrisSamplers, LGPL-3.0, https://github.com/IrisShaders/Iris).
 */
final class Pipeline {
	private static final int SHADOW_TEXTURES = 2;

	final Dimension dimension;
	final Directives directives;
	final PackProperties properties;
	final PackIds names;
	final WorldUniforms world;
	final TextureUnits units;
	final Textures textures;
	final PipelinePrograms programs;
	final Buffers colors;
	final Buffers shadowColors;
	final Draws draws;
	final Terrain terrain;
	final Shadow shadow;
	final EntityReplay twice;
	final DistantTerrain distant;
	final HorizonBox horizon = new HorizonBox();
	final SkyBehindTerrain behind;
	final boolean usesShadow;
	/** "before", "mixed" or "after" the deferred programs */
	final String particles;
	/** Which textures of the color buffers the world is drawn into, before and after the deferred programs */
	final boolean[] sidesBefore;
	final boolean[] sidesAfter;
	/** Whether the deferred programs are done, only what is translucent follows then */
	boolean translucent;

	private final boolean separateSamplers;
	private final Map<String, LinkedProgram.Picture> images = new HashMap<>();
	private final Map<Pass, ScreenPasses> chains = new EnumMap<>(Pass.class);
	private final ScreenPasses last;
	private final Program finalProgram;
	private final PipelinePrograms.Handle finalHandle;
	private final Buffers.Surface result;
	private final CenterDepth centerDepth;
	/** Null until {@link #create} */
	private ConstantUniforms steady;
	private boolean isCreated;
	private final int[] shadowDepths = new int[SHADOW_TEXTURES];
	private final int[] comparing = new int[SHADOW_TEXTURES];
	/** Only to clear the first depth of the shadow, see {@link Buffers} */
	private int shadowClearing;
	/** Whether the second depth of the shadow may be the first one itself while they are the same, see docs/proof/shading.md, 6 */
	private boolean canShare;
	private boolean isShared;
	/** Without translucent things and without the hand */
	private final int[] depths = new int[2];
	private final boolean[] sidesAtEnd;
	private final boolean[] shadowSides;
	private boolean[] reading;
	private boolean[] readingShadow;
	private boolean asksForShadow;
	private boolean asksForCenterDepth;
	/** Which copies of the depth anybody looks at */
	private boolean needsDepthOfSolid;
	private boolean needsDepthWithoutHand;
	private boolean needsShadowOfSolid;
	private int width;
	private int height;
	private int depth;
	private boolean fresh;
	/** Some packs turn their colors into those of the monitor themselves. */
	private final boolean knowsColorSpaces;

	/** Translates everything. Needs neither the graphics card nor the thread that belongs to it, {@link #create} does the rest. */
	static Pipeline translate(ShaderPack pack, Dimension dimension) throws IOException {
		var units = new TextureUnits();
		var textures = new Textures(pack, units, dimension.directives.noiseResolution);
		try {
			return new Pipeline(pack, dimension, units, textures);
		} catch (IOException | RuntimeException broken) {
			// Java does not clean up behind them
			textures.forgetPixels();
			throw broken;
		}
	}

	private Pipeline(ShaderPack pack, Dimension dimension, TextureUnits units, Textures textures) throws IOException {
		this.dimension = dimension;
		this.units = units;
		this.textures = textures;
		directives = dimension.directives;
		properties = pack.properties();
		knowsColorSpaces = properties.flag("supportsColorCorrection", false);
		names = new PackIds(pack.ids());
		String ordering = properties.particles();
		particles = ordering != null ? ordering : dimension.steps(Pass.DEFERRED).isEmpty() ? "mixed" : "after";
		world = new WorldUniforms(directives, names, properties.flag("oldHandLight", true));
		separateSamplers = pack.features().contains(Feature.SEPARATE_HARDWARE_SAMPLERS);
		new CustomUniforms(properties.customs, world).addTo(world.values);
		colors = new Buffers("colortex", directives.colors, properties.sizes);
		shadowColors = new Buffers("shadowcolor", directives.shadowColors, Map.of());
		reading = new boolean[colors.count()];
		readingShadow = new boolean[shadowColors.count()];
		addImages();
		programs = new PipelinePrograms(world.values, images);

		var flipped = new boolean[colors.count()];
		chain(Pass.SETUP, colors, flipped);
		chain(Pass.BEGIN, colors, flipped);
		shadowSides = new boolean[shadowColors.count()];
		chain(Pass.PREPARE, colors, flipped);
		sidesBefore = flipped.clone();
		chain(Pass.DEFERRED, colors, flipped);
		sidesAfter = flipped.clone();
		chain(Pass.COMPOSITE, colors, flipped);
		sidesAtEnd = flipped;
		var untouched = new boolean[colors.count()];
		last = new ScreenPasses(this, colors);
		if (!dimension.finalComputes.isEmpty()) {
			dimension.finalComputes.forEach(compute -> last.add(compute, add(compute, TextureStage.COMPOSITE, untouched)));
			last.then(null, null, null, sidesAtEnd);
		}
		finalProgram = dimension.own(ProgramId.FINAL);
		finalHandle = finalProgram == null ? null : add(finalProgram, TextureStage.COMPOSITE, untouched);
		if (finalProgram != null) {
			for (int buffer : finalProgram.mipmaps) {
				colors.needMipmaps(buffer);
			}
		}
		result = finalProgram == null ? colors.surface(new int[] {0}, sidesAtEnd, null) : null;
		draws = new Draws(this);
		terrain = new Terrain(this);
		twice = new EntityReplay();
		shadow = new Shadow(this);
		distant = new DistantTerrain(this);
		behind = new SkyBehindTerrain(this);

		programs.translate().forEach(handle -> look(handle.shader));
		terrain.prepare(false);
		draws.prepare(false);
		programs.translate().forEach(handle -> look(handle.shader));
		terrain.prepareDepth();
		usesShadow = properties.flag("shadow.enabled", asksForShadow);
		if (usesShadow) {
			chain(Pass.SHADOWCOMP, shadowColors, shadowSides);
			terrain.prepare(true);
			draws.prepare(true);
			distant.prepareShadow();
			programs.translate().forEach(handle -> look(handle.shader));
		} else {
			// Packs do not take care that these compile without a shadow
			chains.put(Pass.SHADOWCOMP, new ScreenPasses(this, shadowColors));
		}
		centerDepth = asksForCenterDepth ? new CenterDepth(programs, world, directives.centerDepthHalfLife) : null;
		programs.translate();
		draws.close();
	}

	/**
	 * Makes it ready to draw with. To be called once.
	 * @param ids the finished {@link PipelinePrograms#jobs}
	 */
	void create(Linker linker, int[] ids) {
		isCreated = true;
		textures.upload();
		if (centerDepth != null) {
			centerDepth.create();
		}
		programs.take(ids);
		world.settle();
		needsDepthOfSolid = programs.read(TextureUnits.DEPTHS + 1);
		needsDepthWithoutHand = programs.read(TextureUnits.DEPTHS + 2);
		needsShadowOfSolid = programs.read(TextureUnits.SHADOW_DEPTHS + 1) || programs.read(TextureUnits.SHADOW_COMPARED + 1);
		steady = new ConstantUniforms(linker, programs,
				Stream.concat(Stream.concat(chains.values().stream(), Stream.of(last)).flatMap(ScreenPasses::handles),
						Stream.ofNullable(finalHandle)).toList(),
				world.values);
		colors.skip(leftovers(), sidesAtEnd);
		behind.settle();
		if (usesShadow) {
			canShare = directives.shadowDepths[0].isReadLike(directives.shadowDepths[1])
					&& draws.variants(true).map(variant -> variant.handle().linked.units)
							.noneMatch(read -> read.get(TextureUnits.SHADOW_DEPTHS + 1) || read.get(TextureUnits.SHADOW_COMPARED + 1));
			createShadow();
		}
		if (Distance.isDrawn()) {
			DistantHorizons.start(distant);
		}
	}

	/** Goes through a whole picture. The setup only runs after everything was cleared, so it is not part of it. */
	private BufferLeftovers leftovers() {
		var leftovers = new BufferLeftovers(colors.count());
		chains.get(Pass.BEGIN).tell(leftovers, true, sidesBefore);
		chains.get(Pass.SHADOWCOMP).tell(leftovers, false, sidesBefore);
		chains.get(Pass.PREPARE).tell(leftovers, true, sidesBefore);
		draws.tell(leftovers, false);
		distant.tell(leftovers, false);
		chains.get(Pass.DEFERRED).tell(leftovers, true, sidesAfter);
		draws.tell(leftovers, true);
		distant.tell(leftovers, true);
		chains.get(Pass.COMPOSITE).tell(leftovers, true, sidesAtEnd);
		last.tell(leftovers, true, sidesAtEnd);
		if (finalProgram != null) {
			leftovers.read(finalHandle, sidesAtEnd);
		} else {
			leftovers.read(0, sidesAtEnd[0]);
		}
		return leftovers;
	}

	private void addImages() {
		textures.addTo(images);
		for (int i = 0; i < colors.count(); i++) {
			int buffer = i;
			images.put("colorimg" + i,
					new LinkedProgram.Picture(() -> colors.texture(buffer, reading[buffer]), imageFormat(colors.format(i))));
		}
		for (int i = 0; i < shadowColors.count(); i++) {
			int buffer = i;
			images.put("shadowcolorimg" + i, new LinkedProgram.Picture(() -> shadowColors.texture(buffer, readingShadow[buffer]),
					imageFormat(shadowColors.format(i))));
		}
	}

	private static int imageFormat(TextureFormat format) {
		return format == TextureFormat.RGBA ? GL_RGBA8 : format.id;
	}

	/** Finds out which buffers a program needs before they are made. */
	private void look(Shader shader) {
		for (var image : shader.images) {
			int color = TextureUnits.numbered(image.name(), "colorimg", colors.count());
			if (color >= 0) {
				colors.use(color);
			}
			int shadow = TextureUnits.numbered(image.name(), "shadowcolorimg", shadowColors.count());
			if (shadow >= 0) {
				shadowColors.use(shadow);
				asksForShadow = true;
			}
		}
		for (var sampler : shader.samplers) {
			String name = sampler.name();
			int color = TextureUnits.color(name);
			if (color >= 0) {
				colors.use(color);
			}
			int shadow = name.equals("shadowcolor") ? 0 : TextureUnits.numbered(name, "shadowcolor", shadowColors.count());
			if (shadow >= 0) {
				shadowColors.use(shadow);
			}
			asksForShadow |= shadow >= 0 || name.startsWith("shadowtex") || name.equals("shadow") || name.equals("watershadow");
			asksForCenterDepth |= name.equals("iris_centerDepthSmooth");
		}
	}

	/** @param second where the pass before ended, afterwards where this one does */
	private void chain(Pass pass, Buffers target, boolean[] second) {
		var chain = new ScreenPasses(this, target);
		var stage = TextureStage.valueOf(pass.name());
		var sides = new BufferSides(second, target::useTwice);
		sides.start(properties.flips.getOrDefault(pass.name().toLowerCase(Locale.ROOT) + "_pre", Map.of()));
		for (var step : dimension.steps(pass)) {
			for (var compute : step.computes()) {
				chain.add(compute, add(compute, stage, sides.touched()));
			}
			var program = step.program();
			if (program == null) {
				chain.then(null, null, null, sides.read());
				continue;
			}
			for (int buffer : program.mipmaps) {
				target.needMipmaps(buffer);
			}
			chain.then(program, add(program, stage, sides.touched()),
					target.surface(program.drawBuffers, sides.written(program.drawBuffers), null), sides.read());
			sides.after(program.drawBuffers, program.flips);
		}
		chains.put(pass, chain);
	}

	private PipelinePrograms.Handle add(Compute compute, TextureStage stage, boolean[] touched) {
		return add(compute.name, compute::translate, stage, touched);
	}

	private PipelinePrograms.Handle add(Program program, TextureStage stage, boolean[] touched) {
		return add(program.name, () -> program.translate(Inputs.screen(), AlphaTest.OFF), stage, touched);
	}

	private PipelinePrograms.Handle add(String name, Supplier<Shader> translation, TextureStage stage, boolean[] touched) {
		return programs.add(name, translation, List.of(), shader -> sampler -> {
			int color = TextureUnits.color(sampler.name());
			// Once a program wrote the buffer, it counts more than the texture that the pack put in its place
			int override = color >= 0 && touched[color] ? -1 : textures.override(stage, sampler.name());
			int unit = override >= 0 ? override : color >= 0 ? TextureUnits.COLORS + color : unit(sampler.name(), shader);
			return unit < 0 ? TextureUnits.COLORS : unit;
		});
	}

	/**
	 * For programs that draw things of the world.
	 * @param textured whether the vertices have texture coordinates, and light likewise
	 */
	ToIntFunction<Shader.Uniform> units(Shader shader, boolean textured, boolean lit) {
		return sampler -> {
			String name = sampler.name();
			int override = textures.override(TextureStage.GBUFFERS, name);
			if (override >= 0) {
				return override;
			}
			int color = TextureUnits.color(name);
			int unit = switch (name) {
				case "lightmap" -> lit ? TextureUnits.LIGHT : TextureUnits.WHITE;
				case "iris_overlay" -> TextureUnits.OVERLAY;
				case "normals" -> TextureUnits.NORMALS;
				case "specular" -> TextureUnits.SPECULAR;
				default -> color > 3 ? TextureUnits.COLORS + color : color >= 0 ? -1 : unit(name, shader);
			};
			return unit >= 0 ? unit : textured ? TextureUnits.ALBEDO : TextureUnits.WHITE;
		};
	}

	/** The unit of what every program may read, or -1 */
	private int unit(String name, Shader shader) {
		int custom = textures.custom(name);
		if (custom >= 0) {
			return custom;
		}
		return switch (name) {
			case "noisetex" -> TextureUnits.NOISE;
			case "iris_centerDepthSmooth" -> TextureUnits.CENTER_DEPTH;
			case "gdepthtex", "depthtex0" -> TextureUnits.DEPTHS;
			case "depthtex1" -> TextureUnits.DEPTHS + 1;
			case "depthtex2" -> TextureUnits.DEPTHS + 2;
			case "dhDepthTex", "dhDepthTex0" -> TextureUnits.DISTANT_DEPTHS;
			case "dhDepthTex1" -> TextureUnits.DISTANT_DEPTHS + 1;
			case "watershadow", "shadowtex0" -> TextureUnits.SHADOW_DEPTHS;
			case "shadow" ->
				TextureUnits.SHADOW_DEPTHS + (shader.samplers.stream().anyMatch(sampler -> sampler.name().equals("watershadow")) ? 1 : 0);
			case "shadowtex1" -> TextureUnits.SHADOW_DEPTHS + 1;
			case "shadowtex0HW" -> TextureUnits.SHADOW_COMPARED;
			case "shadowtex1HW" -> TextureUnits.SHADOW_COMPARED + 1;
			case "shadowcolor" -> TextureUnits.SHADOW_COLORS;
			default -> {
				int color = TextureUnits.numbered(name, "shadowcolor", shadowColors.count());
				yield color < 0 ? -1 : TextureUnits.SHADOW_COLORS + color;
			}
		};
	}

	int width() {
		return width;
	}

	int height() {
		return height;
	}

	int depth() {
		return depth;
	}

	int shadowDepth() {
		return shadowDepths[0];
	}

	private void createShadow() {
		int size = directives.shadowResolution;
		for (int i = 0; i < SHADOW_TEXTURES; i++) {
			var wish = directives.shadowDepths[i];
			int texture = shadowDepths[i] = glCreateTextures(GL_TEXTURE_2D);
			glTextureStorage2D(texture, wish.mipmap ? 32 - Integer.numberOfLeadingZeros(size) : 1, GL_DEPTH_COMPONENT24, size, size);
			int filter = wish.nearest ? GL_NEAREST : GL_LINEAR;
			int smaller = !wish.mipmap ? filter : wish.nearest ? GL_NEAREST_MIPMAP_NEAREST : GL_LINEAR_MIPMAP_LINEAR;
			glTextureParameteri(texture, GL_TEXTURE_MIN_FILTER, smaller);
			glTextureParameteri(texture, GL_TEXTURE_MAG_FILTER, filter);
			glTextureParameteri(texture, GL_TEXTURE_WRAP_S, GL_CLAMP_TO_EDGE);
			glTextureParameteri(texture, GL_TEXTURE_WRAP_T, GL_CLAMP_TO_EDGE);
			glTextureParameteriv(texture, GL_TEXTURE_SWIZZLE_RGBA, new int[] {GL_RED, GL_RED, GL_RED, GL_ONE});
			if (wish.compare && !separateSamplers) {
				glTextureParameteri(texture, GL_TEXTURE_COMPARE_MODE, GL_COMPARE_REF_TO_TEXTURE);
			}
			glClearTexImage(texture, 0, GL_DEPTH_COMPONENT, GL_FLOAT, new float[] {1});
			int sampler = comparing[i] = glCreateSamplers();
			glSamplerParameteri(sampler, GL_TEXTURE_MIN_FILTER, smaller);
			glSamplerParameteri(sampler, GL_TEXTURE_MAG_FILTER, filter);
			glSamplerParameteri(sampler, GL_TEXTURE_WRAP_S, GL_CLAMP_TO_EDGE);
			glSamplerParameteri(sampler, GL_TEXTURE_WRAP_T, GL_CLAMP_TO_EDGE);
			glSamplerParameteri(sampler, GL_TEXTURE_COMPARE_MODE, GL_COMPARE_REF_TO_TEXTURE);
			glBindSampler(TextureUnits.SHADOW_COMPARED + i, sampler);
		}
		shadowClearing = glCreateFramebuffers();
		glNamedFramebufferTexture(shadowClearing, GL_DEPTH_ATTACHMENT, shadowDepths[0], 0);
		shadowColors.create(size, size);
		shadowColors.clear(true, null);
	}

	private void resize(RenderTarget target) throws IOException {
		if (width == target.width && height == target.height && depth == target.getDepthTextureId()) {
			return;
		}
		width = target.width;
		height = target.height;
		depth = target.getDepthTextureId();
		units.forget();
		distant.resize(width, height);
		colors.create(width, height);
		textures.create(width, height);
		glDeleteTextures(depths);
		int format = glGetTextureLevelParameteri(depth, 0, GL_TEXTURE_INTERNAL_FORMAT);
		for (int i = 0; i < depths.length; i++) {
			// Copies need the very same format, which Minecraft leaves to the driver
			depths[i] = GlStateManager._genTexture();
			GlStateManager._bindTexture(depths[i]);
			nglTexImage2D(GL_TEXTURE_2D, 0, format, width, height, 0, GL_DEPTH_COMPONENT, GL_FLOAT, 0);
			glTextureParameteri(depths[i], GL_TEXTURE_MIN_FILTER, GL_NEAREST);
			glTextureParameteri(depths[i], GL_TEXTURE_MAG_FILTER, GL_NEAREST);
			glTextureParameteri(depths[i], GL_TEXTURE_WRAP_S, GL_CLAMP_TO_EDGE);
			glTextureParameteri(depths[i], GL_TEXTURE_WRAP_T, GL_CLAMP_TO_EDGE);
		}
		fresh = true;
	}

	/** Which textures the next programs read */
	void read(Buffers buffers, boolean[] sides) {
		if (buffers == colors) {
			reading = sides;
			readingShadow = shadowSides;
		} else {
			readingShadow = sides;
		}
	}

	/** Only binds what is not there yet. */
	void bindColors(LinkedProgram program) {
		for (int left = program.colors; left != 0; left &= left - 1) {
			int buffer = Integer.numberOfTrailingZeros(left);
			units.bind(TextureUnits.COLORS + buffer, colors.texture(buffer, reading[buffer]));
		}
		for (int left = program.shadowColors; left != 0; left &= left - 1) {
			int buffer = Integer.numberOfTrailingZeros(left);
			units.bind(TextureUnits.SHADOW_COLORS + buffer, shadowColors.texture(buffer, readingShadow[buffer]));
		}
	}

	/** After Minecraft cleared its own picture */
	void begin(float partialTick, Matrix4f view, Matrix4f projection, float[] fog) throws IOException {
		translucent = false;
		resize(Minecraft.getInstance().getMainRenderTarget());
		world.begin(partialTick, view, projection);
		steady.next(world.picture, System.nanoTime());
		textures.begin();
		units.bind(TextureUnits.DEPTHS, depth);
		units.bind(TextureUnits.DEPTHS + 1, depths[0]);
		units.bind(TextureUnits.DEPTHS + 2, depths[1]);
		distant.begin();
		for (int i = 0; i < SHADOW_TEXTURES && usesShadow; i++) {
			bindShadow(i, isShared ? 0 : i);
		}
		if (centerDepth != null) {
			centerDepth.begin(units);
		}
		colors.clear(fresh, new float[] {fog[0], fog[1], fog[2], 1});
		if (fresh) {
			fresh = false;
			run(Pass.SETUP);
		}
		run(Pass.BEGIN);
		read(colors, sidesBefore);
	}

	boolean isEmpty(Pass pass) {
		return chains.get(pass).isEmpty();
	}

	Stream<LinkedProgram> linked(Pass pass) {
		return chains.get(pass).linked();
	}

	private void run(Pass pass) {
		boolean shadow = pass == Pass.SHADOWCOMP;
		chains.get(pass).run(shadow ? directives.shadowResolution : width, shadow ? directives.shadowResolution : height);
	}

	/** After the shadow and before the first thing of the world */
	void prepare() {
		run(Pass.PREPARE);
		read(colors, sidesBefore);
	}

	/** Everything solid is there but the hand. */
	void beforeHand() {
		if (centerDepth != null) {
			centerDepth.measure(units, world.picture);
		}
		if (needsDepthWithoutHand) {
			copyDepth(depths[1]);
		}
	}

	void beforeTranslucent() {
		if (needsDepthOfSolid) {
			copyDepth(depths[0]);
		}
		distant.beforeTranslucent();
		run(Pass.DEFERRED);
		translucent = true;
		read(colors, sidesAfter);
	}

	private void copyDepth(int to) {
		glCopyImageSubData(depth, GL_TEXTURE_2D, 0, 0, 0, 0, to, GL_TEXTURE_2D, 0, 0, 0, 0, width, height, 1);
	}

	void end() {
		run(Pass.COMPOSITE);
		last.run(width, height);
		var target = Minecraft.getInstance().getMainRenderTarget();
		if (finalProgram == null) {
			glBlitNamedFramebuffer(result.id(), target.frameBufferId, 0, 0, result.width, result.height, 0, 0, width, height,
					GL_COLOR_BUFFER_BIT, GL_NEAREST);
		} else {
			target.bindWrite(true);
			ScreenQuad.start();
			textures.bindStorages();
			read(colors, sidesAtEnd);
			for (int buffer : finalProgram.mipmaps) {
				colors.smooth(buffer, sidesAtEnd[buffer]);
			}
			bindColors(finalHandle.current);
			Blending.replace(finalProgram);
			finalHandle.current.use(world.picture);
			ScreenQuad.draw();
			ScreenQuad.stop();
		}
		colors.sharpen();
		colors.settle(sidesAtEnd);
		target.bindWrite(true);
		if (!knowsColorSpaces) {
			ColorSpace.current().apply(target.getColorTextureId());
		}
	}

	void beginShadow() {
		read(shadowColors, new boolean[shadowColors.count()]);
		terrain.blendsShadow = true;
		RenderSystem.depthMask(true);
		glClearNamedFramebufferfv(shadowClearing, GL_DEPTH, 0, new float[] {1});
		shadowColors.clear(false, null);
	}

	private void bindShadow(int number, int depth) {
		units.bind(TextureUnits.SHADOW_DEPTHS + number, shadowDepths[depth]);
		units.bind(TextureUnits.SHADOW_COMPARED + number, shadowDepths[depth]);
	}

	void beforeTranslucentShadow() {
		if (!needsShadowOfSolid) {
			return;
		}
		int size = directives.shadowResolution;
		isShared = canShare && !terrain.blendsShadow && !distant.hasShadow();
		bindShadow(1, isShared ? 0 : 1);
		if (isShared) {
			return;
		}
		glCopyImageSubData(shadowDepths[0], GL_TEXTURE_2D, 0, 0, 0, 0, shadowDepths[1], GL_TEXTURE_2D, 0, 0, 0, 0, size, size, 1);
	}

	void endShadow() {
		for (int i = 0; i < SHADOW_TEXTURES; i++) {
			if (directives.shadowDepths[i].mipmap && !(isShared && i > 0)) {
				glGenerateTextureMipmap(shadowDepths[i]);
			}
		}
		for (int i = 0; i < shadowColors.count(); i++) {
			if (shadowColors.isUsed(i) && directives.shadowColors[i].mipmap) {
				shadowColors.smooth(i, false);
			}
		}
		run(Pass.SHADOWCOMP);
		shadowColors.settle(shadowSides);
		read(colors, sidesBefore);
	}

	void delete() {
		if (!isCreated) {
			textures.forgetPixels();
			twice.delete();
			return;
		}
		if (Distance.isLoaded()) {
			DistantHorizons.stop();
		}
		distant.delete();
		steady.delete();
		programs.delete();
		colors.delete();
		shadowColors.delete();
		textures.delete();
		draws.delete();
		twice.delete();
		horizon.delete();
		for (int i = 0; i < SHADOW_TEXTURES; i++) {
			glBindSampler(TextureUnits.SHADOW_COMPARED + i, 0);
		}
		glDeleteTextures(depths);
		glDeleteTextures(shadowDepths);
		glDeleteSamplers(comparing);
		glDeleteFramebuffers(shadowClearing);
		if (centerDepth != null) {
			centerDepth.delete();
		}
	}

	/** Whether the shader of the shadow does more than filling a map of what the light sees */
	static boolean doesMore(Shader shader) {
		return !shader.images.isEmpty() || hasOwnStage(shader);
	}

	/** Whether the pack makes triangles by itself or has buffers of its own */
	static boolean hasOwnStage(Shader shader) {
		return shader.sources.containsKey(Stage.GEOMETRY)
				|| shader.blocks.stream().anyMatch(block -> block.type().equals("buffer") && !block.name().startsWith("iris_")
						&& !block.name().startsWith("Damascium"));
	}
}
