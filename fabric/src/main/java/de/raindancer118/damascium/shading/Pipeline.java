package de.raindancer118.damascium.shading;

import static org.lwjgl.opengl.GL45C.*;

import com.mojang.blaze3d.pipeline.RenderTarget;
import com.mojang.blaze3d.platform.GlStateManager;
import com.mojang.blaze3d.systems.RenderSystem;
import de.raindancer118.damascium.engine.ScaledWorld;
import de.raindancer118.damascium.platform.Platform;
import de.raindancer118.damascium.shaders.AlphaTest;
import de.raindancer118.damascium.shaders.Compute;
import de.raindancer118.damascium.shaders.Dimension;
import de.raindancer118.damascium.shaders.Directives;
import de.raindancer118.damascium.shaders.Feature;
import de.raindancer118.damascium.shaders.Inputs;
import de.raindancer118.damascium.shaders.LiveOptions;
import de.raindancer118.damascium.shaders.PackProperties;
import de.raindancer118.damascium.shaders.Pass;
import de.raindancer118.damascium.shaders.Program;
import de.raindancer118.damascium.shaders.Shader;
import de.raindancer118.damascium.shaders.ShaderPack;
import de.raindancer118.damascium.shaders.Stage;
import de.raindancer118.damascium.shaders.TextureStage;
import java.io.IOException;
import java.util.EnumMap;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.stream.Stream;
import net.minecraft.client.Minecraft;
import org.joml.Matrix4f;
import org.joml.Vector2f;

/**
 * Everything that a pack needs to draw one dimension.
 *
 * <p>The order of the passes and which texture each of them sees are those of Iris (IrisRenderingPipeline, CompositeRenderer,
 * ShadowRenderer, IrisSamplers, LGPL-3.0, https://github.com/IrisShaders/Iris).
 */
final class Pipeline {
	private static final int DEPTH_COPIES = 2;

	final Dimension dimension;
	final Directives directives;
	final PackProperties properties;
	final PackIds packIds;
	final WorldUniforms world;
	final TextureUnits units;
	final Textures textures;
	final SamplerUnits samplerUnits;
	final PipelinePrograms programs;
	final Buffers colors;
	final Buffers shadowColors;
	final Draws draws;
	final Terrain terrain;
	final Shadow shadow;
	final EntityReplay replay = new EntityReplay();
	final DistantTerrain distant;
	final HorizonBox horizon = new HorizonBox();
	final SkyBehindTerrain skyBehindTerrain;
	final boolean usesShadow;
	/** As {@link ShaderPack#knowsDistant}. */
	final boolean knowsDistant;
	/** "before", "mixed" or "after" the deferred programs. */
	final String particles;
	/** Which textures of the color buffers the world is drawn into, before and after the deferred programs. */
	final boolean[] sidesBefore;
	final boolean[] sidesAfter;
	/** Some packs turn their colors into those of the monitor themselves. */
	private final boolean knowsColorSpaces;
	/** Null if the pack has none, or fills it by itself. */
	final VoxelVolume voxels;
	private final Map<String, LinkedProgram.Picture> images = new HashMap<>();
	private final Map<Pass, ScreenPasses> chains = new EnumMap<>(Pass.class);
	private final FinalPass finalPass;
	/** Null if no program asks for it. */
	private final CenterDepth centerDepth;
	private final ShadowDepths shadowDepths;
	private final boolean[] sidesAtEnd;
	private final boolean[] shadowSides;

	/** Whether the deferred programs are done, only what is translucent follows then. */
	boolean translucent;
	/** Which textures the programs read that come next. */
	private boolean[] reading;
	private boolean[] readingShadow;
	private boolean asksForShadow;
	private boolean asksForCenterDepth;
	private boolean isCreated;
	/** Null until {@link #create}. */
	private ConstantUniforms constants;
	/** Copies of the depth, without translucent things and without the hand. Only made if anybody looks at them. */
	private final int[] depthCopies = new int[DEPTH_COPIES];
	private boolean needsDepthOfSolid;
	private boolean needsDepthWithoutHand;
	private boolean needsShadowOfSolid;
	/** By kind of {@link SurfaceMap}, for textures without one. Null if no program looks at them. */
	private int[] plainSurfaces;
	/** By which the pack moves the whole picture, null if it does not say. */
	private final UniformValue shiftX;
	private final UniformValue shiftY;
	private final Vector2f shift = new Vector2f();
	private int width;
	private int height;
	/** Of the window. It has more pixels if the player wants the world with fewer, see {@link ScaledWorld}. */
	private int windowWidth;
	private int windowHeight;
	private int depth;
	/** Whose depth that is, see {@link Renewed}. */
	private int texturesOfGame;
	/** Whether some textures come from another version of the pack. */
	private boolean isContinuing;
	/** Whether the textures are new, so nothing is in them yet. */
	private boolean isFresh;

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

	/** The order matters: what a program reads and draws into depends on those that were asked for before it. */
	private Pipeline(ShaderPack pack, Dimension dimension, TextureUnits units, Textures textures) throws IOException {
		this.dimension = dimension;
		this.units = units;
		this.textures = textures;
		directives = dimension.directives;
		properties = pack.properties();
		knowsColorSpaces = properties.flag("supportsColorCorrection", false);
		packIds = new PackIds(pack.ids());
		knowsDistant = pack.knowsDistant();
		particles = particles();
		world = new WorldUniforms(directives, packIds, properties.flag("oldHandLight", true), properties.shadowPictures);
		new CustomUniforms(properties.customs, world).addTo(world.values);
		pack.live().names().forEach(name -> world.values.put(name, value(pack.live(), name)));
		boolean isShifted = properties.shift.size() == 2;
		shiftX = isShifted ? world.values.get(properties.shift.get(0)) : null;
		shiftY = isShifted ? world.values.get(properties.shift.get(1)) : null;
		colors = new Buffers("colortex", directives.colors, properties.sizes);
		shadowColors = new Buffers("shadowcolor", directives.shadowColors, Map.of());
		shadowDepths = new ShadowDepths(directives, units, pack.features().contains(Feature.SEPARATE_HARDWARE_SAMPLERS));
		reading = new boolean[colors.count()];
		readingShadow = new boolean[shadowColors.count()];
		addImages();
		voxels = VoxelVolume.of(properties, textures, packIds);
		samplerUnits = new SamplerUnits(textures, directives);
		programs = new PipelinePrograms(world.values, images);

		var sides = new boolean[colors.count()];
		addChain(Pass.SETUP, colors, sides);
		addChain(Pass.BEGIN, colors, sides);
		addChain(Pass.PREPARE, colors, sides);
		sidesBefore = sides.clone();
		addChain(Pass.DEFERRED, colors, sides);
		sidesAfter = sides.clone();
		addChain(Pass.COMPOSITE, colors, sides);
		sidesAtEnd = sides;
		finalPass = new FinalPass(this, sidesAtEnd);
		draws = new Draws(this);
		terrain = new Terrain(this);
		shadow = new Shadow(this);
		distant = new DistantTerrain(this);
		skyBehindTerrain = new SkyBehindTerrain(this);

		translatePrograms();
		terrain.prepare(false);
		draws.prepare(false);
		translatePrograms();
		terrain.prepareDepth();
		distant.prepareDepth();
		usesShadow = properties.flag("shadow.enabled", asksForShadow);
		shadowSides = new boolean[shadowColors.count()];
		prepareShadow();
		centerDepth = asksForCenterDepth ? new CenterDepth(programs, world, directives.centerDepthHalfLife) : null;
		programs.translate();
		draws.close();
	}

	/** What a slider says right now. */
	private static UniformValue value(LiveOptions options, String name) {
		return options.isInteger(name) ? UniformValue.ints(1, false, to -> to[0] = (int) options.number(name))
				: UniformValue.floats(1, false, to -> to[0] = options.number(name));
	}

	private String particles() {
		String wish = properties.particles();
		if (Platform.isLoaded("asyncparticles") && !"before".equals(wish)) {
			// It always draws all of them
			return "after";
		}
		if (wish != null) {
			return wish;
		}
		return dimension.steps(Pass.DEFERRED).isEmpty() ? "mixed" : "after";
	}

	private void prepareShadow() {
		if (!usesShadow) {
			// Packs do not take care that these compile without a shadow
			chains.put(Pass.SHADOWCOMP, new ScreenPasses(this, shadowColors));
			return;
		}
		addChain(Pass.SHADOWCOMP, shadowColors, shadowSides);
		terrain.prepare(true);
		draws.prepare(true);
		distant.prepareShadow();
		translatePrograms();
	}

	/** Translates everything that was asked for since the last time, and notes what it needs. */
	private void translatePrograms() {
		programs.translate().forEach(handle -> noteNeeds(handle.shader));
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
		world.followWanted();
		needsDepthOfSolid = programs.read(TextureUnits.DEPTHS + 1);
		needsDepthWithoutHand = programs.read(TextureUnits.DEPTHS + 2);
		needsShadowOfSolid = programs.read(TextureUnits.SHADOW_DEPTHS + 1) || programs.read(TextureUnits.SHADOW_COMPARED + 1);
		if (programs.read(TextureUnits.NORMALS) || programs.read(TextureUnits.SPECULAR)) {
			plainSurfaces = textures.plainSurfaces();
		}
		var ofScreen = Stream.concat(chains.values().stream().flatMap(ScreenPasses::handles), finalPass.handles()).toList();
		constants = new ConstantUniforms(linker, programs, ofScreen, world.values);
		colors.skipUnseen(findLeftovers(), sidesAtEnd);
		skyBehindTerrain.checkPrograms();
		if (usesShadow) {
			createShadow();
		}
		if (Distance.isDrawn()) {
			distant.start();
		}
	}

	private void createShadow() {
		shadowDepths.create(draws.variants(true).map(variant -> variant.handle().linked.units)
				.noneMatch(read -> read.get(TextureUnits.SHADOW_DEPTHS + 1) || read.get(TextureUnits.SHADOW_COMPARED + 1)));
		shadowColors.create(directives.shadowResolution, directives.shadowResolution);
		shadowColors.clear(true, null);
	}

	/** Goes through a whole picture. The setup only runs after everything was cleared, so it is not part of it. */
	private BufferLeftovers findLeftovers() {
		var leftovers = new BufferLeftovers(colors.count());
		chains.get(Pass.BEGIN).reportTo(leftovers, true, sidesBefore);
		chains.get(Pass.SHADOWCOMP).reportTo(leftovers, false, sidesBefore);
		chains.get(Pass.PREPARE).reportTo(leftovers, true, sidesBefore);
		draws.reportTo(leftovers, false);
		distant.reportTo(leftovers, false);
		chains.get(Pass.DEFERRED).reportTo(leftovers, true, sidesAfter);
		draws.reportTo(leftovers, true);
		distant.reportTo(leftovers, true);
		chains.get(Pass.COMPOSITE).reportTo(leftovers, true, sidesAtEnd);
		finalPass.reportTo(leftovers);
		return leftovers;
	}

	private void addImages() {
		textures.addTo(images);
		for (int i = 0; i < colors.count(); i++) {
			int buffer = i;
			images.put("colorimg" + i,
					new LinkedProgram.Picture(() -> colors.texture(buffer, reading[buffer]), GlTextures.sizedFormat(colors.format(i))));
		}
		for (int i = 0; i < shadowColors.count(); i++) {
			int buffer = i;
			images.put("shadowcolorimg" + i, new LinkedProgram.Picture(() -> shadowColors.texture(buffer, readingShadow[buffer]),
					GlTextures.sizedFormat(shadowColors.format(i))));
		}
	}

	/** Finds out which buffers a program needs before they are made. */
	private void noteNeeds(Shader shader) {
		for (var image : shader.images) {
			int color = TextureUnits.numbered(image.name(), "colorimg", colors.count());
			if (color >= 0) {
				colors.use(color);
			}
			int shadowColor = TextureUnits.numbered(image.name(), "shadowcolorimg", shadowColors.count());
			if (shadowColor >= 0) {
				shadowColors.use(shadowColor);
				asksForShadow = true;
			}
		}
		for (var sampler : shader.samplers) {
			String name = sampler.name();
			int color = TextureUnits.color(name);
			if (color >= 0) {
				colors.use(color);
			}
			int shadowColor = samplerUnits.shadowColor(name);
			if (shadowColor >= 0) {
				shadowColors.use(shadowColor);
			}
			asksForShadow |= shadowColor >= 0 || name.startsWith("shadowtex") || name.equals("shadow") || name.equals("watershadow");
			asksForCenterDepth |= name.equals("iris_centerDepthSmooth");
		}
	}

	/** @param second which textures the pass before left for reading, afterwards those that this one leaves */
	private void addChain(Pass pass, Buffers target, boolean[] second) {
		var chain = new ScreenPasses(this, target);
		var stage = TextureStage.valueOf(pass.name());
		var sides = new BufferSides(second, target::useBoth);
		sides.start(properties.flips.getOrDefault(pass.name().toLowerCase(Locale.ROOT) + "_pre", Map.of()));
		for (var step : dimension.steps(pass)) {
			for (var compute : step.computes()) {
				chain.add(compute, add(compute, stage, sides.touched()));
			}
			var program = step.program();
			if (program == null) {
				chain.endStep(sides.read());
				continue;
			}
			for (int buffer : program.mipmaps) {
				target.needMipmaps(buffer);
			}
			chain.endStep(program, add(program, stage, sides.touched()),
					target.surface(program.drawBuffers, sides.written(program.drawBuffers), null), sides.read());
			sides.after(program.drawBuffers, program.flips);
		}
		chains.put(pass, chain);
	}

	/** @param written which color buffers a program of the same pass has already drawn into */
	PipelinePrograms.Handle add(Compute compute, TextureStage stage, boolean[] written) {
		return programs.add(compute.name, compute::translate, List.of(), samplerUnits.ofScreen(stage, written));
	}

	PipelinePrograms.Handle add(Program program, TextureStage stage, boolean[] written) {
		return programs.add(program.name, () -> program.translate(Inputs.screen(), AlphaTest.OFF), List.of(),
				samplerUnits.ofScreen(stage, written));
	}

	int width() {
		return width;
	}

	/** @return as {@link TerrainPasses#shift} */
	Vector2f shift() {
		return shiftX == null || shiftY == null ? null : shift.set(now(shiftX), now(shiftY));
	}

	private float now(UniformValue value) {
		value.refresh(world.picture);
		return value.number(0);
	}

	int height() {
		return height;
	}

	/** The depth texture of the game, which everything of the world is drawn into. */
	int depth() {
		return depth;
	}

	/** What a program of the shadow draws into, with the depth of what the light sees. */
	Buffers.Surface shadowSurface(Program program) {
		return shadowColors.surface(program.drawBuffers, new boolean[shadowColors.count()], shadowDepths::drawn);
	}

	private void resize(RenderTarget target) throws IOException {
		int textures = ((Renewed) target).damascium$textures();
		var window = ScaledWorld.window();
		if (texturesOfGame == textures && windowWidth == window.width && windowHeight == window.height) {
			return;
		}
		texturesOfGame = textures;
		windowWidth = window.width;
		windowHeight = window.height;
		width = target.width;
		height = target.height;
		depth = target.getDepthTextureId();
		units.forget();
		distant.resize(width, height);
		colors.create(width, height, properties.enlarged, windowWidth, windowHeight);
		this.textures.create(width, height);
		createDepthCopies();
		isFresh = true;
	}

	private void createDepthCopies() {
		glDeleteTextures(depthCopies);
		// Copies need the very same format, which Minecraft leaves to the driver
		int format = glGetTextureLevelParameteri(depth, 0, GL_TEXTURE_INTERNAL_FORMAT);
		for (int i = 0; i < DEPTH_COPIES; i++) {
			depthCopies[i] = GlStateManager._genTexture();
			GlStateManager._bindTexture(depthCopies[i]);
			nglTexImage2D(GL_TEXTURE_2D, 0, format, width, height, 0, GL_DEPTH_COMPONENT, GL_FLOAT, 0);
			GlTextures.setSampling(depthCopies[i], GL_NEAREST);
		}
	}

	/** Which textures the next programs read. */
	void read(Buffers buffers, boolean[] sides) {
		if (buffers == colors) {
			reading = sides;
			readingShadow = shadowSides;
		} else {
			readingShadow = sides;
		}
	}

	/** The next things are drawn with this texture. */
	void bindSurfaceMaps(int albedo) {
		if (plainSurfaces != null) {
			SurfaceMaps.bind(units, albedo, plainSurfaces);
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

	/** After Minecraft cleared its own picture. */
	void begin(float partialTick, Matrix4f view, Matrix4f projection, float[] fog) throws IOException {
		translucent = false;
		resize(Minecraft.getInstance().getMainRenderTarget());
		world.begin(partialTick, view, projection);
		constants.next(world.picture, System.nanoTime());
		textures.begin();
		if (voxels != null) {
			voxels.update(world.camera());
		}
		units.bind(TextureUnits.DEPTHS, depth);
		units.bind(TextureUnits.DEPTHS + 1, depthCopies[0]);
		units.bind(TextureUnits.DEPTHS + 2, depthCopies[1]);
		distant.begin();
		if (usesShadow) {
			shadowDepths.bind();
		}
		if (centerDepth != null) {
			centerDepth.begin(units);
		}
		colors.clear(isFresh, new float[] {fog[0], fog[1], fog[2], 1});
		if (isFresh) {
			isFresh = false;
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
		boolean isShadow = pass == Pass.SHADOWCOMP;
		chains.get(pass).run(isShadow ? directives.shadowResolution : width, isShadow ? directives.shadowResolution : height);
	}

	/** After the shadow and before the first thing of the world. */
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
			copyDepth(depthCopies[1]);
		}
	}

	void beforeTranslucent() {
		if (needsDepthOfSolid) {
			copyDepth(depthCopies[0]);
		}
		distant.beforeTranslucent();
		run(Pass.DEFERRED);
		translucent = true;
		read(colors, sidesAfter);
	}

	private void copyDepth(int to) {
		GlTextures.copy(depth, to, width, height);
	}

	void end() {
		run(Pass.COMPOSITE);
		var screen = properties.enlarged.isEmpty() ? Minecraft.getInstance().getMainRenderTarget() : ScaledWorld.enlarging();
		finalPass.run(screen, screen.width, screen.height);
		colors.resetFilters();
		colors.endPicture(sidesAtEnd);
		screen.bindWrite(true);
		if (!knowsColorSpaces) {
			ColorSpace.current().apply(screen.getColorTextureId());
		}
	}

	void beginShadow() {
		read(shadowColors, new boolean[shadowColors.count()]);
		terrain.blendsShadow = true;
		RenderSystem.depthMask(true);
		shadowDepths.clear();
		shadowColors.clear(false, null);
	}

	void beforeTranslucentShadow() {
		if (needsShadowOfSolid) {
			shadowDepths.keepSolid(terrain.blendsShadow || distant.hasShadow());
		}
	}

	void endShadow() {
		shadowDepths.makeMipmaps();
		for (int i = 0; i < shadowColors.count(); i++) {
			if (shadowColors.isUsed(i) && directives.shadowColors[i].mipmap) {
				shadowColors.makeMipmaps(i, false);
			}
		}
		run(Pass.SHADOWCOMP);
		shadowColors.endPicture(shadowSides);
		read(colors, sidesBefore);
	}

	/**
	 * Before {@link #create}: goes on where another version of the same pack has stopped, so that nothing has to begin from black. The
	 * other one cannot draw any more, only {@link #delete} is left for it.
	 */
	void continueFrom(Pipeline before) {
		isContinuing = true;
		colors.continueFrom(before.colors);
		textures.continueFrom(before.textures);
		world.continueFrom(before.world);
	}

	void delete() {
		if (voxels != null) {
			voxels.delete();
		}
		if (!isCreated) {
			if (isContinuing) {
				colors.delete();
				textures.delete();
			}
			textures.forgetPixels();
			replay.delete();
			return;
		}
		if (Distance.isLoaded()) {
			DistantHorizons.stop();
		}
		distant.delete();
		constants.delete();
		programs.delete();
		colors.delete();
		shadowColors.delete();
		textures.delete();
		draws.delete();
		replay.delete();
		horizon.delete();
		shadowDepths.delete();
		glDeleteTextures(depthCopies);
		if (centerDepth != null) {
			centerDepth.delete();
		}
	}

	/** Whether the shader of the shadow does more than filling a map of what the light sees. */
	static boolean doesMore(Shader shader) {
		return !shader.images.isEmpty() || hasOwnStage(shader);
	}

	/** Whether the pack makes triangles by itself or has buffers of its own. */
	static boolean hasOwnStage(Shader shader) {
		return shader.reshapes()
				|| shader.blocks.stream().anyMatch(block -> block.type().equals("buffer") && !block.name().startsWith("iris_")
						&& !block.name().startsWith("Damascium"));
	}
}
