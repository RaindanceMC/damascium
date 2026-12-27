package de.raindancer118.damascium.engine;

import com.mojang.blaze3d.platform.GlStateManager;
import com.mojang.blaze3d.systems.RenderSystem;
import de.raindancer118.damascium.shading.BlockMark;
import de.raindancer118.damascium.shading.TerrainPasses;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.Vec3;
import org.joml.Matrix4f;
import org.joml.Vector3f;
import org.lwjgl.opengl.GL11C;
import org.lwjgl.opengl.GL14C;
import org.lwjgl.opengl.GL20C;
import org.lwjgl.opengl.GL30C;
import org.lwjgl.opengl.GL45C;

/**
 * A shader pack that looks like Minecraft, to compare pixels: the terrain read by pack.glsl with Minecraft's own terrain, shadows of what
 * the engine chose with shadows of everything, and moving corners with and without culling.
 */
public final class PlainPasses implements TerrainPasses {
	private static final String[] ALPHA_TEST = {"0.0", "0.5", "0.1", "0.0", "0.1"};
	private static final String VERTEX = """
			uniform mat4 ModelViewMat;
			uniform mat4 ProjMat;
			uniform mat4 Light;
			uniform int FogShape;
			uniform sampler2D Sampler2;
			uniform vec4 ColorModulator;
			out float vertexDistance;
			out vec4 vertexColor;
			out vec2 texCoord0;
			out vec3 lightPlace;
			void main() {
				damascium_inputs();
				vec3 pos = iris_Position;
			#ifdef SWAYS
				vec3 way = fract((iris_Position + damascium_CameraOffset + vec3(damascium_CameraBlock & 1023)) * 0.13);
				pos += 0.2 * sin(6.28 * way.yzx);
			#endif
				gl_Position = ProjMat * ModelViewMat * vec4(pos, 1.0);
				vertexDistance = FogShape == 0 ? length(pos) : max(length(pos.xz), abs(pos.y));
				vec2 light = vec2(iris_UV2) / 256.0;
				vertexColor = iris_Color * textureLod(Sampler2, clamp(light, vec2(0.5 / 16.0), vec2(15.5 / 16.0)), 0.0) * ColorModulator;
				texCoord0 = iris_UV0;
				lightPlace = (Light * vec4(pos, 1.0)).xyz;
				damascium_outputs();
			}
			""";
	private static final String ONLY_DEPTH = """
			uniform sampler2D Sampler0;
			in vec2 texCoord0;
			in vec4 vertexColor;
			void main() {
				if (texture(Sampler0, texCoord0).a * vertexColor.a <= ALPHA_TEST) discard;
			}
			""";
	private static final String SHADOW = """
			#ifdef SHADOWED
				vec3 at = lightPlace * 0.5 + 0.5;
				if (at.z - 0.002 > texture(Map, at.xy).r) color.rgb *= 0.4;
			#endif
				fragColor = color;
			""";
	private static final int MAP_SIZE = 4096;
	private static final float MAP_REACH = 160;
	private static final int MAP_UNIT = 13;

	/** null while the terrain is drawn without any pack. */
	public static PlainPasses current;
	/** Holds a real pack to one of the two ways: all depth first or everything at once. null lets the engine choose. */
	public static Boolean depthOfPack = System.getProperty("duel.depth") == null ? null : Boolean.getBoolean("duel.depth");
	/** Holds the engine without a pack to one of the two ways of lemma 14: everything in view or only what is not hidden. */
	public static Boolean everythingInView = System.getProperty("duel.direct") == null ? null : Boolean.getBoolean("duel.direct");

	private final boolean shadows;
	private final boolean sways;
	/** Compare with this one: nothing is left out. */
	private final boolean everything;
	private final Program[] picture = new Program[Layer.COUNT];
	private final Program[] light = new Program[Layer.COUNT];
	private final Program[] depth = new Program[Layer.COUNT];
	private final Vector3f towardsLight = new Vector3f(0.5F, 0.6F, 0.3F).normalize();
	private final Matrix4f lightView = new Matrix4f().lookAlong(new Vector3f(towardsLight).negate(), new Vector3f(0, 1, 0));
	private final Matrix4f lightProjection = new Matrix4f().ortho(-MAP_REACH, MAP_REACH, -MAP_REACH, MAP_REACH, -400, 400);
	private int map;
	private int mapBuffer;
	private int minecraftsBuffer;
	private boolean lit;
	private boolean colorless;
	/** null lets the engine choose. */
	private Boolean depthFirst;

	private PlainPasses(boolean shadows, boolean sways, boolean everything) {
		this.shadows = shadows;
		this.sways = sways;
		this.everything = everything;
	}

	/** Whether the wall at the end of the terrain nearby only stands where something reaches it. */
	public static void narrowEdge(boolean on) {
		NearEdge.isNarrow = on;
	}

	public static void pairs(boolean on) {
		QuadStore.pairing = on;
		// Nothing else about the engine changes, so it would keep its meshes
		Minecraft.getInstance().levelRenderer.allChanged();
	}

	public static void pack(boolean on) {
		current = on ? new PlainPasses(false, false, false) : null;
	}

	public static void shadows(boolean on) {
		current = new PlainPasses(true, false, !on);
		Minecraft.getInstance().smartCull = on;
	}

	public static void sway(boolean on) {
		current = new PlainPasses(false, true, !on);
	}

	public static void depth(boolean on) {
		current = new PlainPasses(false, true, false);
		current.depthFirst = on;
	}

	public static boolean second(boolean usual) {
		return everythingInView == null ? usual : everythingInView;
	}

	/** @param renderer takes the next frame for the first one from where the camera is */
	public static void forgetView(Object renderer) {
		((TerrainRenderer) renderer).isSameView = false;
	}

	public static boolean depthFirst(boolean usual) {
		return depthOfPack != null ? depthOfPack : current == null || current.depthFirst == null ? usual : current.depthFirst;
	}

	/** Culling that allows for a thousand blocks of movement does nothing. */
	public static float movement(float usual) {
		return current != null && current.everything ? 1000 : usual;
	}

	private Program program(int layer) {
		var programs = lit ? light : colorless ? depth : picture;
		if (programs[layer] == null) {
			programs[layer] = Program.link("plain",
					Program.compile(GL20C.GL_VERTEX_SHADER, head(layer) + BlockMark.DECODE + PackPainter.inputs(layer, lit) + VERTEX),
					Program.compile(GL20C.GL_FRAGMENT_SHADER, head(layer) + fragment()));
		}
		return programs[layer];
	}

	/** Minecraft's own terrain, darker where the shadow map says so. */
	private String fragment() {
		if (lit) {
			return ONLY_DEPTH;
		}
		var fragment = ShaderTexts.read("terrain.fsh").replace("	fragColor = color;", SHADOW)
				.replace("in float vertexDistance;", "in float vertexDistance;\nin vec3 lightPlace;\nuniform sampler2D Map;");
		return colorless ? fragment.replace("out vec4 fragColor;", "vec4 fragColor;") : fragment;
	}

	private String head(int layer) {
		return "#version 430 core\n#pragma STDGL invariant(all)\n"
				+ (layer == Layer.SOLID || layer == Layer.TRANSLUCENT ? lit ? "#define ALPHA_TEST 0.0\n" : ""
						: "#define ALPHA_TEST " + ALPHA_TEST[layer] + "\n")
				+ (shadows ? "#define SHADOWED\n" : "") + (sways ? "#define SWAYS\n" : "");
	}

	/** Before the picture, while the engine knows what is around. */
	public void drawShadows(Vec3 camera) {
		if (!shadows) {
			return;
		}
		if (map == 0) {
			map = GL45C.glCreateTextures(GL11C.GL_TEXTURE_2D);
			GL45C.glTextureStorage2D(map, 1, GL14C.GL_DEPTH_COMPONENT24, MAP_SIZE, MAP_SIZE);
			GL45C.glTextureParameteri(map, GL11C.GL_TEXTURE_MIN_FILTER, GL11C.GL_NEAREST);
			GL45C.glTextureParameteri(map, GL11C.GL_TEXTURE_MAG_FILTER, GL11C.GL_NEAREST);
			mapBuffer = GL45C.glCreateFramebuffers();
			GL45C.glNamedFramebufferTexture(mapBuffer, GL30C.GL_DEPTH_ATTACHMENT, map, 0);
			GL45C.glNamedFramebufferDrawBuffer(mapBuffer, GL11C.GL_NONE);
		}
		minecraftsBuffer = GL11C.glGetInteger(GL30C.GL_DRAW_FRAMEBUFFER_BINDING);
		lit = true;
		GL45C.glClearNamedFramebufferfv(mapBuffer, GL11C.GL_DEPTH, 0, new float[] {1});
		for (var type : new RenderType[] {RenderType.solid(), RenderType.cutoutMipped(), RenderType.cutout()}) {
			Minecraft.getInstance().levelRenderer.renderSectionLayer(type, camera.x, camera.y, camera.z, lightView, lightProjection);
		}
		lit = false;
	}

	@Override
	public int begin(int layer, Matrix4f view, Matrix4f projection) {
		var program = program(layer);
		if (lit) {
			GlStateManager._glBindFramebuffer(GL30C.GL_FRAMEBUFFER, mapBuffer);
			GlStateManager._viewport(0, 0, MAP_SIZE, MAP_SIZE);
			RenderSystem.disableCull();
		}
		program.use();
		program.set("ModelViewMat", view);
		program.set("ProjMat", projection);
		program.set("Light", lightProjection.mul(lightView, new Matrix4f()));
		program.set("FogShape", RenderSystem.getShaderFogShape().getIndex());
		program.set("FogStart", RenderSystem.getShaderFogStart());
		program.set("FogEnd", RenderSystem.getShaderFogEnd());
		program.set("FogColor", RenderSystem.getShaderFogColor());
		program.set("ColorModulator", RenderSystem.getShaderColor());
		program.set("Sampler0", 0);
		program.set("Sampler2", 2);
		program.set("Map", MAP_UNIT);
		for (int unit : new int[] {2, 0}) {
			RenderSystem.activeTexture(GL30C.GL_TEXTURE0 + unit);
			RenderSystem.bindTexture(RenderSystem.getShaderTexture(unit));
		}
		if (!lit && shadows) {
			GL45C.glBindTextureUnit(MAP_UNIT, map);
		}
		return program.id();
	}

	@Override
	public boolean hasDepth() {
		return depthFirst != null;
	}

	@Override
	public int beginDepth(int layer, Matrix4f view, Matrix4f projection) {
		colorless = true;
		int id = begin(layer, view, projection);
		colorless = false;
		return id;
	}

	@Override
	public void end() {
		if (lit) {
			GlStateManager._glBindFramebuffer(GL30C.GL_FRAMEBUFFER, minecraftsBuffer);
			GlStateManager._viewport(0, 0, width(), height());
			RenderSystem.enableCull();
		}
	}

	@Override
	public int depthTexture() {
		return Minecraft.getInstance().getMainRenderTarget().getDepthTextureId();
	}

	@Override
	public int width() {
		return Minecraft.getInstance().getMainRenderTarget().width;
	}

	@Override
	public int height() {
		return Minecraft.getInstance().getMainRenderTarget().height;
	}

	@Override
	public boolean everyShadow() {
		return everything;
	}

	@Override
	public float closeReach() {
		return 0;
	}

	@Override
	public boolean isShadow() {
		return lit;
	}

	@Override
	public float shadowReach() {
		return -1;
	}

	@Override
	public float shadowDepth() {
		return Float.MAX_VALUE;
	}

	@Override
	public Vector3f lightDirection() {
		return towardsLight;
	}

	@Override
	public int id(BlockState state) {
		return 7;
	}

	@Override
	public int layer(BlockState state, int layer) {
		return layer;
	}

	@Override
	public boolean shadesItself() {
		return false;
	}

	@Override
	public boolean occlusionInAlpha() {
		return false;
	}

	@Override
	public float occlusion() {
		return 1;
	}

	@Override
	public boolean needsMeshesOf(TerrainPasses other) {
		return false;
	}
}
