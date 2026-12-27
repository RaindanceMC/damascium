package de.raindancer118.damascium.shaders;

import java.util.List;

/**
 * Tells the dh_ programs of a pack where the vertices of Distant Horizons come from.
 *
 * <p>The vertex formats and what the names of a pack mean for them come from Iris (DHTerrainTransformer, DHGenericTransformer, LGPL-3.0,
 * https://github.com/IrisShaders/Iris) and from the shaders of Distant Horizons (LGPL-3.0,
 * https://gitlab.com/distant-horizons-team/distant-horizons).
 */
public final class DistantInputs {
	/** The attributes of {@link #terrain} by their number: place and light, color, material and side. */
	public static final List<String> TERRAIN = List.of("iris_Place", "iris_Color", "iris_Extra");
	/** Where the depth of solid far terrain begins, in blocks. */
	public static final int NEAR = 4;
	/** The attributes of {@link #boxes} by their number, all but the first count per box. */
	public static final List<String> BOXES = List.of("iris_Corner", "iris_Color", "iris_Scale", "iris_Chunk", "iris_InChunk",
			"iris_Material");

	private static final String MATRICES = "uniform mat4 iris_ModelViewMat; uniform mat4 iris_ProjMat; uniform mat3 iris_NormalMat;\n";
	/** The bits above the light push a corner a bit to the side, so that neighbours do not flicker: 0 stays, 1 forward, 3 back. */
	private static final String PUSH = MATRICES + """
			const vec3 iris_sides[6] = vec3[6](vec3(0, -1, 0), vec3(0, 1, 0), vec3(0, 0, -1), vec3(0, 0, 1), vec3(-1, 0, 0), vec3(1, 0, 0));
			float iris_push(uint bits) { return (bits & 1u) == 0u ? 0.0 : (bits & 2u) == 0u ? 0.01 : -0.01; }
			""";
	private static final String PLACE = """
			in uvec4 iris_Place; in vec4 iris_Color; in uvec4 iris_Extra;
			uniform vec3 iris_ModelOffset;
			vec4 iris_vertex() {
				return vec4(vec3(iris_Place.xyz) + vec3(iris_push(iris_Place.w >> 8), 0, iris_push(iris_Place.w >> 12)) + iris_ModelOffset, 1);
			}
			""";
	/** Whether Minecraft's terrain covers all of the four pixels that the graphics card works on together. */
	private static final String BEHIND_NEAR = """
			uniform sampler2D iris_NearDepth; uniform bool iris_IsNearDrawn;
			bool iris_isBehindNear() {
				vec2 middle = floor(gl_FragCoord.xy * 0.5) * 2.0 + 1.0;
				return iris_IsNearDrawn && all(lessThan(textureGather(iris_NearDepth, middle / vec2(textureSize(iris_NearDepth, 0))), vec4(1.0)));
			}
			""";
	private static final String BOX = MATRICES + """
			in vec3 iris_Corner; in vec4 iris_Color; in vec3 iris_Scale; in ivec3 iris_Chunk; in vec3 iris_InChunk; in int iris_Material;
			uniform ivec3 iris_GroupChunk; uniform vec3 iris_GroupInChunk; uniform ivec3 iris_CameraChunk; uniform vec3 iris_CameraInChunk;
			uniform vec2 iris_BoxLight;
			const vec3 iris_sides[6] = vec3[6](vec3(0, 0, -1), vec3(0, 0, 1), vec3(-1, 0, 0), vec3(1, 0, 0), vec3(0, -1, 0), vec3(0, 1, 0));
			vec4 iris_vertex() {
				return vec4(iris_Corner * iris_Scale + vec3((iris_Chunk + iris_GroupChunk - iris_CameraChunk) * 16)
					+ (iris_InChunk + iris_GroupInChunk - iris_CameraInChunk), 1);
			}
			""";

	private static final String COLOR_OF_WATER = "vec4(damascium_graded(iris_Color.rgb, damascium_from), iris_Color.a)";
	private static final String COLOR_OF_PLAIN_WATER = COLOR_OF_WATER.replace("iris_Color.rgb",
			"iris_Extra.x == FAR_WATER ? farTint(iris_Color.rgb, damascium_texture) : iris_Color.rgb");
	/** Nearby its texture has the alpha. */
	private static final String COLOR_OF_WATER_NEARBY = COLOR_OF_PLAIN_WATER.replace("iris_Color.a",
			"iris_Extra.x == FAR_WATER ? 1.0 : iris_Color.a");
	private static final String COLOR_OF_BLOCKS = "vec4(damascium_graded(iris_Color.rgb, damascium_from), 1.0)";

	/** What the functions of FarLook do to the water of a pack. Not every pack asks for the material, so that has to be handed on. */
	private static final String LOOK_OF_WATER = """
			vec4 damascium_finished(vec4 color, vec3 from, float isWater) {
				// Nearby the pack makes waves as well
				float light = damascium_waves(from, max(length(dFdx(from.xz)), length(dFdy(from.xz))), 1.0);
				return isWater == 0.0 ? color : vec4(color.rgb * light, damascium_cleared(color.a, from));
			}
			vec3 damascium_strengthened(vec3 part, vec3 from) {
				return vec3(damascium_strengthened(part.x, from), damascium_strengthened(part.y, from), damascium_strengthened(part.z, from));
			}
			""";

	/**
	 * What a face would say about itself if it were a block nearby. Its texture has only two colors, one for water and one for the rest,
	 * and each corner looks at another place of its color. See docs/proof/horizon.md, 10.
	 */
	private static final String AS_BLOCKS = """
			uniform mat4 iris_ProjMatInverse;
			vec2 damascium_middleOfTexture() { return vec2(iris_Extra.x == FAR_WATER ? 0.75 : 0.25, 0.5); }
			vec2 damascium_onTexture() {
				return damascium_middleOfTexture() + farWay(iris_Extra.y) * (vec2(damascium_end) - 0.5) * vec2(0.2, 0.4);
			}
			vec4 damascium_tangentOfFace() {
				vec3 right = vec3(farSize(iris_Extra.y, 1u, 0u)) * farWay(iris_Extra.y).x;
				vec3 down = vec3(farSize(iris_Extra.y, 0u, 1u)) * farWay(iris_Extra.y).y;
				return vec4(right, dot(down, cross(right, iris_sides[iris_Extra.y])) < 0.0 ? -1.0 : 1.0);
			}
			vec4 damascium_blockOfFace() { return vec4(farTextures[damascium_texture].block.xy, 0.0, 1.0); }
			vec4 damascium_middleOfBlock() {
				vec2 inwards = 0.5 - vec2(damascium_end);
				vec3 way = vec3(farSize(iris_Extra.y, 1u, 0u)) * inwards.x + vec3(farSize(iris_Extra.y, 0u, 1u)) * inwards.y;
				return vec4((way - 0.5 * iris_sides[iris_Extra.y]) * 64.0, farTextures[damascium_texture].block.z);
			}
			""";

	/**
	 * For {@link PerPixel}: leaves only the block of the face that is seen at a place of the picture, from -1 to 1, and returns the first
	 * corner of the triangle that is seen there. See docs/proof/horizon.md, 10.
	 */
	private static final String BLOCK_OF_FACE = """
			float damascium_area(vec2 first, vec2 second) {
				return first.x * second.y - first.y * second.x;
			}

			int damascium_takeBlock(vec2 seen) {
				uint side = damascium_side;
				uvec3 lowest = farPlace(damascium_face.words[0], damascium_face.words[1]);
				mat4 toPicture = iris_ProjMat * iris_ModelViewMat;
				vec4 begin = toPicture * vec4(vec3(damascium_section.corner - damascium_CameraBlock + ivec3(lowest)) - damascium_CameraOffset, 1.0);
				vec4 along = toPicture * vec4(farSize(side, 1u, 0u), 0.0);
				vec4 across = toPicture * vec4(farSize(side, 0u, 1u), 0.0);
				vec2 from = begin.xy - seen * begin.w;
				vec2 right = along.xy - seen * along.w;
				vec2 up = across.xy - seen * across.w;
				vec2 place = vec2(damascium_area(up, from), damascium_area(from, right)) / damascium_area(right, up);
				vec2 block = max(vec2(0.0), min(vec2(damascium_part.zw) - 1.0, floor(place)));
				damascium_part = uvec4(block, 1u, 1u);
				damascium_isCut = true;
				uint second = damascium_corners[side] >> 8;
				return dot(abs(place - block - vec2(second & 1u, second >> 1 & 1u)), vec2(1.0)) < 1.0 ? 0 : 2;
			}
			""";

	/**
	 * Large faces are off by a part of their size on a map of shadows that a pack has bent. This moves them away from the light until they
	 * do not shade themselves. See docs/proof/horizon.md, 10.
	 */
	private static final String BEHIND_ITSELF = """
			uniform float damascium_Reach;
			vec4 damascium_behindItself() {
				// Sections nearby are not on the map either if they are further away than the pack wants, see isWithin in cull.csh
				ivec3 lowest = damascium_section.corner + ivec3(farPlace(damascium_face.words[0], damascium_face.words[1]));
				vec3 section = vec3(farSection(lowest, damascium_side) * 16 - damascium_CameraBlock) - damascium_CameraOffset;
				damascium_gone = damascium_gone || any(greaterThan(abs(section + 8.0), vec3(damascium_Reach + 9.125)));
				vec3 toLight = vec3(iris_ModelViewMat[0].z, iris_ModelViewMat[1].z, iris_ModelViewMat[2].z);
				float diagonal = length(vec3(farSize(iris_Extra.y, damascium_part.z, damascium_part.w)));
				float fromMiddle = length((iris_ModelViewMat * vec4(damascium_from, 1.0)).xy);
				float middle = 0.1 / iris_ProjMat[0].x;
				float off = diagonal * diagonal * 0.125 / middle * (1.0 + middle / (middle + max(fromMiddle - diagonal, 0.0)));
				float facing = clamp(abs(dot(iris_sides[iris_Extra.y], toLight)), 0.1, 1.0);
				float behind = damascium_side < 6u ? min(off, diagonal) * sqrt(1.0 - facing * facing) / facing : 0.0;
				return vec4(damascium_from - toLight * behind, 1.0);
			}
			""";

	/** The hand is drawn between solid far terrain and its water, but is not in the depth that the water is drawn into. */
	private static final String BEHIND_HAND = """
			uniform sampler2D iris_NearDepth;
			bool damascium_isHidden() { return texelFetch(iris_NearDepth, ivec2(gl_FragCoord.xy), 0).r < gl_FragCoord.z - 1e-6; }
			""";

	/** Whether the wall of NearEdge lets the blocks through at this place. */
	private static final String BEFORE_RING = """
			bool damascium_isBeforeRing(float isShared, vec3 from) {
				float away = length(from.xz);
				float end = ringEnd(gl_FragCoord.xy, damascium_Ring.xy, damascium_Ring.w);
				// There is no wall if the line of sight reaches the sea before
				bool isBelowSea = damascium_Ring.z < 0.0 && from.y * end < damascium_Ring.z * away;
				return isShared != 0.0 && (away < end || isBelowSea);
			}
			""";

	/**
	 * Packs know one color for a face, the mean of its texture and of what takes light from its corners. This is how both are spread, and
	 * what a plant looks like. {@link PerPixel} knows two of the functions by their names.
	 */
	private static final String PATTERN = """
			uniform sampler2D iris_Atlas;
			vec2 damascium_right(vec2 onFace) { return dFdx(onFace); }
			vec2 damascium_up(vec2 onFace) { return dFdy(onFace); }
			vec3 damascium_patterned(vec2 onFace, uvec2 pattern) {
				vec2 right = damascium_right(onFace);
				vec2 up = damascium_up(onFace);
				vec2 size = farSizeOf(pattern);
				return farPattern(iris_Atlas, onFace, right, up, pattern) * farShade(onFace, abs(right) + abs(up), pattern)
					/ farShade(0.5 * size, size, pattern);
			}
			vec4 damascium_blade(vec2 onFace, uvec2 pattern) { return farBlade(iris_Atlas, onFace, pattern); }
			vec3 damascium_times(vec3 color, vec3 light) { return color * light; }
			vec4 damascium_times(vec4 color, vec3 light) { return vec4(color.rgb * light, color.a); }
			""";

	/**
	 * With its lowest quality, Complementary (r5.9) takes all sunlight from water because it wants to work it out in a simpler way later
	 * on. That it only does nearby, so everything beyond was dark blue. Without this line it does the same for both.
	 */
	private static final String DARK_WATER = "shadowMult = vec3(0.0);";

	private DistantInputs() {}

	/**
	 * For dh_terrain, which comes before the colors of Minecraft's terrain. If bool iris_IsNearDrawn says that the depth of that is there
	 * already, in iris_NearDepth, nothing is worked out for what it covers. See docs/proof/shading.md, 18.
	 *
	 * @param corners see {@link #terrain}
	 */
	public static Inputs opaqueTerrain(String corners) {
		if (corners == null) {
			return terrain(BEHIND_NEAR, null).hiddenIf("iris_isBehindNear()");
		}
		return textured(corners).tint("damascium_times(%s, damascium_patterned(damascium_placeOnFace, damascium_patternOfFace))")
				.depthFirst();
	}

	/**
	 * For dh_terrain as well, but draws the sheets of plants. They have the light of the ground they stand on, as most packs do it nearby.
	 *
	 * @param corners see {@link #terrain}, never null
	 * @param material from {@link PackProperties#farPlants}, or 0. Distant Horizons has no plants, and what packs do with light in leaves
	 * suits them best
	 */
	public static Inputs plants(String corners, int material) {
		var inputs = textured(corners).vertex("gl_Normal", "vec3", "iris_sides[1]");
		if (material == 0) {
			inputs.vertex("dhMaterialId", "int", "1");
		} else {
			inputs.vertex("dhMaterialId", "int", Integer.toString(material))
					.vertex("gl_MultiTexCoord0", "vec2", "vec2(damascium_end.x, 1u - damascium_end.y)");
		}
		return inputs
				.leftOutIf("damascium_blade(damascium_placeOnFace, damascium_patternOfFace).a < 0.1")
				.tint("damascium_times(%s, damascium_blade(damascium_placeOnFace, damascium_patternOfFace).rgb)")
				.depthFirst();
	}

	private static Inputs textured(String corners) {
		return terrain(BEHIND_NEAR + PATTERN, corners).hiddenIf("iris_isBehindNear()")
				.blend("damascium_placeOnFace", "vec2", "damascium_onFace")
				.pass("damascium_patternOfFace", "uvec2", "damascium_pattern");
	}

	/**
	 * For dh_water.
	 *
	 * @param corners null for vertices of Distant Horizons, vec3 iris_ModelOffset is where their section stands then, seen from the camera.
	 * Or a text with the functions of FarTerrain.inputs, which find the same without any attribute, and those of FarLook.
	 */
	public static Inputs terrain(String corners) {
		return terrain("", corners);
	}

	/**
	 * For dh_shadow.
	 *
	 * @param corners see {@link #terrain}
	 */
	public static Inputs shadow(String corners) {
		return corners == null ? terrain(null) : terrain(BEHIND_ITSELF, corners).vertex("gl_Vertex", "vec4", "damascium_behindItself()");
	}

	/**
	 * For dh_water, with everything about it that the player can change.
	 *
	 * <p>Towards the horizon the water ends behind the last piece of its floor. Some packs take that for the sky (Sildur's Vibrant).
	 *
	 * @param corners see {@link #terrain}, never null
	 * @param isBlended whether the first thing that the pack writes is a color that is laid over what is behind the water
	 * @param isPlain whether gl_Color is only the color of the biome. Distant Horizons has the mean of the texture in there, but some packs
	 * have something of their own for that. With both, water would get darker where the chunks end
	 */
	public static Inputs water(String corners, boolean isBlended, boolean isPlain) {
		var inputs = terrain(LOOK_OF_WATER, corners).vertex("gl_Color", "vec4", isPlain ? COLOR_OF_PLAIN_WATER : COLOR_OF_WATER)
				.blend("damascium_place", "vec3", "damascium_from")
				.pass("damascium_isWater", "float", "iris_Extra.x == FAR_WATER ? 1.0 : 0.0")
				.scaleReflections("damascium_strengthened(%s, damascium_place)").neverEmpty("dhDepthTex0");
		return isBlended ? inputs.finish("damascium_finished(%s, damascium_place, damascium_isWater)") : inputs;
	}

	/**
	 * For packs without any program for far terrain: those for the terrain nearby draw it as well.
	 *
	 * @param corners see {@link #terrain}, never null
	 */
	public static Inputs nearby(String corners, boolean arePlants) {
		var inputs = arePlants ? plants(corners, 0) : opaqueTerrain(corners).declare(BLOCK_OF_FACE).forPixels("damascium_takeBlock");
		// Its depth is not that of the game, and whoever works out a place from that must not notice
		return asBlocks(inputs).vertex("gl_Color", "vec4", COLOR_OF_BLOCKS)
				.everywhere("gl_ProjectionMatrixInverse", "mat4", "iris_ProjMatInverse")
				.everywhere("gbufferProjection", "mat4", "iris_ProjMat")
				.everywhere("gbufferProjectionInverse", "mat4", "iris_ProjMatInverse")
				.everywhere("near", "float", NEAR + ".0");
	}

	/**
	 * Likewise for {@link #water}, which is drawn with the projection of the game. The texture has the alpha of water nearby. Both blend,
	 * so no pixel may have both.
	 *
	 * @param corners as {@link #terrain}, but from FarTerrain.sharedInputs
	 */
	public static Inputs waterNearby(String corners, boolean isBlended) {
		var inputs = asBlocks(water(corners, isBlended, true)).declare(BEHIND_HAND + BEFORE_RING)
				.vertex("gl_Color", "vec4", COLOR_OF_WATER_NEARBY)
				.pass("damascium_shared", "float", "damascium_isShared ? 1.0 : 0.0")
				.leftOutIf("damascium_isHidden() || damascium_isBeforeRing(damascium_shared, damascium_place)");
		// It has the waves that the pack makes nearby
		return isBlended ? inputs.finish("vec4(%1$s.rgb, damascium_isWater == 0.0 ? %1$s.a : damascium_cleared(%1$s.a, damascium_place))")
				: inputs;
	}

	/** Likewise for the programs that draw the terrain nearby into the map of shadows. */
	public static Inputs shadowNearby(String corners, boolean isWater) {
		return asBlocks(shadow(corners))
				.vertex("gl_Color", "vec4", isWater ? COLOR_OF_WATER_NEARBY : COLOR_OF_BLOCKS);
	}

	private static Inputs asBlocks(Inputs inputs) {
		inputs.unwanted = null;
		return inputs.declare(AS_BLOCKS)
				.vertex("gl_MultiTexCoord0", "vec2", "damascium_onTexture()")
				.vertex("gl_MultiTexCoord1", "ivec2", "ivec2(iris_Place.w >> 4 & 15u, iris_Place.w & 15u) * 16")
				.vertex("mc_Entity", "vec4", "damascium_blockOfFace()")
				.vertex("mc_midTexCoord", "vec4", "vec4(damascium_middleOfTexture(), 0.0, 1.0)")
				.vertex("at_tangent", "vec4", "damascium_tangentOfFace()")
				.vertex("at_midBlock", "vec4", "damascium_middleOfBlock()")
				.everywhere("gl_TextureMatrix[1]", "mat4", Inputs.LIGHT_MATRIX)
				.everywhere("gl_TextureMatrix[2]", "mat4", Inputs.LIGHT_MATRIX)
				.pass("entityColor", "vec4", "vec4(0)");
	}

	private static Inputs terrain(String declarations, String corners) {
		var inputs = corners == null ? new Inputs(330, PUSH + PLACE + declarations)
				: new Inputs(430, PUSH + corners + declarations).main("damascium_inputs(); iris_main(); damascium_outputs();");
		if (corners == null) {
			common(inputs);
		} else {
			common(inputs).vertex("gl_Color", "vec4", "vec4(damascium_graded(iris_Color.rgb, damascium_from), iris_Color.a)");
		}
		return inputs.manyCorners().leaveOut(DARK_WATER).vertex("gl_Normal", "vec3", "iris_sides[iris_Extra.y]")
				.vertex("gl_MultiTexCoord1", "vec2", "(vec2(iris_Place.w >> 4 & 15u, iris_Place.w & 15u) + 0.5) / 16.0")
				.vertex("dhMaterialId", "int", "int(iris_Extra.x)");
	}

	/**
	 * For dh_generic, which draws boxes like clouds and beacon beams. Places are split into chunk and rest, iris_BoxLight is block and sky.
	 */
	public static Inputs boxes() {
		return common(new Inputs(330, BOX))
				.vertex("gl_Normal", "vec3", "iris_sides[gl_VertexID / 4]")
				.vertex("gl_MultiTexCoord1", "vec2", "(iris_BoxLight + 0.5) / 16.0")
				.vertex("dhMaterialId", "int", "iris_Material");
	}

	private static Inputs common(Inputs inputs) {
		return inputs.vertex("gl_Vertex", "vec4", "iris_vertex()")
				.vertex("gl_Color", "vec4", "iris_Color")
				.vertex("gl_MultiTexCoord0", "vec4", "vec4(0, 0, 0, 1)")
				.everywhere("gl_ModelViewMatrix", "mat4", "iris_ModelViewMat")
				.everywhere("gl_ProjectionMatrix", "mat4", "iris_ProjMat")
				.everywhere("gl_NormalMatrix", "mat3", "iris_NormalMat");
	}
}
