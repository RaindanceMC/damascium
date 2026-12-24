package de.raindancer118.damascium.shading;

import static org.lwjgl.opengl.GL45C.*;

import de.raindancer118.damascium.shaders.Directives;
import de.raindancer118.damascium.shaders.Shader;
import de.raindancer118.damascium.shaders.Stage;
import java.util.ArrayList;
import java.util.BitSet;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.function.IntSupplier;
import java.util.function.ToIntFunction;
import org.lwjgl.BufferUtils;

/** A program that the driver took, with the uniforms and images it really uses. */
final class LinkedProgram {
	/** One uniform of the program and which version of its value the driver has. */
	private static final class Slot {
		final UniformValue value;
		final int location;
		final int type;
		int version;

		Slot(UniformValue value, int location, int type) {
			this.value = value;
			this.location = location;
			this.type = type;
		}
	}

	/** An image is the texture that is the current one when the program runs. */
	record Picture(IntSupplier texture, int format) {}

	/** What can change between two parts of the same mesh, see {@link VertexMarks.Run}. */
	private static final Set<String> RUN = Set.of("entityId", "blockEntityId", "currentRenderedItemId", "renderStage");

	final int id;
	/** Only read by the benchmark, which measures each program for itself. */
	final String name;
	/** The color buffers that it reads, one bit for each, and those of the shadow. */
	int colors;
	int shadowColors;
	/** The color buffers that it uses as images. */
	int colorImages;
	/** All texture units that it reads. */
	final BitSet units = new BitSet();
	/** How many invocations one group of a compute shader has, null for all other programs. */
	final int[] groupSize;
	private final Slot[] perPicture;
	private final Slot[] perDraw;
	/** Those of {@link #perDraw} that can change between two parts of the same mesh. */
	private final Slot[] perRun;
	private final boolean asksForEntity;
	private final boolean asksForBlockEntity;
	private final boolean asksForItem;
	private final boolean asksForStage;
	/** The only thing that Minecraft changes between the sky and the terrain. */
	final boolean asksForFog;
	/** Whether it reads or writes an image, packs declare more of them than they use. */
	final boolean usesImages;
	private final Picture[] pictures;
	/** The last one that {@link #perPicture} was uploaded for. */
	private int picture = -1;

	/**
	 * @param choice the texture unit for a sampler
	 * @param images what stands behind an image uniform, null for unknown ones
	 */
	LinkedProgram(int id, String name, Shader shader, Map<String, UniformValue> values, ToIntFunction<Shader.Uniform> choice,
			Map<String, Picture> images) {
		this.id = id;
		this.name = name;
		var perPicture = new ArrayList<Slot>();
		var perDraw = new ArrayList<Slot>();
		var perRun = new HashMap<String, Slot>();
		asksForFog = findUniforms(values, perPicture, perDraw, perRun);
		this.perPicture = perPicture.toArray(Slot[]::new);
		this.perDraw = perDraw.toArray(Slot[]::new);
		this.perRun = perRun.values().toArray(Slot[]::new);
		asksForEntity = perRun.containsKey("entityId");
		asksForBlockEntity = perRun.containsKey("blockEntityId");
		asksForItem = perRun.containsKey("currentRenderedItemId");
		asksForStage = perRun.containsKey("renderStage");
		for (var sampler : shader.samplers) {
			int location = glGetUniformLocation(id, sampler.name());
			if (location >= 0) {
				read(location, choice.applyAsInt(sampler));
			}
		}
		var pictures = new ArrayList<Picture>();
		usesImages = findImages(shader, images, pictures);
		this.pictures = pictures.toArray(Picture[]::new);
		if (shader.sources.containsKey(Stage.COMPUTE)) {
			groupSize = new int[3];
			glGetProgramiv(id, GL_COMPUTE_WORK_GROUP_SIZE, groupSize);
		} else {
			groupSize = null;
		}
	}

	/** @return whether the program looks at the fog */
	private boolean findUniforms(Map<String, UniformValue> values, List<Slot> perPicture, List<Slot> perDraw, Map<String, Slot> perRun) {
		boolean asksForFog = false;
		var size = BufferUtils.createIntBuffer(1);
		var type = BufferUtils.createIntBuffer(1);
		int count = glGetProgrami(id, GL_ACTIVE_UNIFORMS);
		for (int i = 0; i < count; i++) {
			String uniform = glGetActiveUniform(id, i, size, type);
			asksForFog |= uniform.startsWith("fog") || uniform.startsWith("iris_Fog");
			var value = values.get(uniform);
			int location = glGetUniformLocation(id, uniform);
			if (value == null || location < 0) {
				continue;
			}
			value.isWanted = true;
			var slot = new Slot(value, location, type.get(0));
			(value.perDraw ? perDraw : perPicture).add(slot);
			if (RUN.contains(uniform)) {
				perRun.put(uniform, slot);
			}
		}
		return asksForFog;
	}

	private void read(int location, int unit) {
		units.set(unit);
		glProgramUniform1i(id, location, unit);
		if (unit >= TextureUnits.COLORS && unit < TextureUnits.COLORS + Directives.COLORS) {
			colors |= 1 << unit - TextureUnits.COLORS;
		} else if (unit >= TextureUnits.SHADOW_COLORS && unit < TextureUnits.SHADOW_COLORS + Directives.SHADOW_COLORS) {
			shadowColors |= 1 << unit - TextureUnits.SHADOW_COLORS;
		}
	}

	/**
	 * @param found gets those that are known
	 * @return whether the program uses any image, also an unknown one
	 */
	private boolean findImages(Shader shader, Map<String, Picture> images, List<Picture> found) {
		boolean usesAny = false;
		for (var image : shader.images) {
			int location = glGetUniformLocation(id, image.name());
			usesAny |= location >= 0;
			var picture = images.get(image.name());
			if (location >= 0 && picture != null) {
				glProgramUniform1i(id, location, found.size());
				found.add(picture);
				int color = TextureUnits.numbered(image.name(), "colorimg", Directives.COLORS);
				colorImages |= color < 0 ? 0 : 1 << color;
			}
		}
		return usesAny;
	}

	/** Hands over what changed since the last time and makes it the current program. */
	void use(int picture) {
		if (this.picture != picture) {
			this.picture = picture;
			upload(perPicture, picture);
		}
		upload(perDraw, picture);
		for (int i = 0; i < pictures.length; i++) {
			glBindImageTexture(i, pictures[i].texture.getAsInt(), 0, true, 0, GL_READ_WRITE, pictures[i].format);
		}
		glUseProgram(id);
	}

	/** For the next part of the same mesh, right after {@link #use}. */
	void useForNextRun(int picture) {
		upload(perRun, picture);
	}

	/** Whether the program can see that two parts of a mesh belong to different things. If not, one draw is enough for both. */
	boolean tellsApart(VertexMarks.Run one, VertexMarks.Run other) {
		return asksForEntity && one.entity() != other.entity() || asksForBlockEntity && one.blockEntity() != other.blockEntity()
				|| asksForItem && one.item() != other.item() || asksForStage && one.stage() != other.stage();
	}

	/** The color buffers that it can look at in any way, one bit for each. */
	int allColors() {
		return colors | colorImages;
	}

	boolean writesImages() {
		return pictures.length > 0;
	}

	private void upload(Slot[] slots, int picture) {
		for (var slot : slots) {
			slot.value.refresh(picture);
			if (slot.version != slot.value.version) {
				slot.version = slot.value.version;
				upload(slot.location, slot.type, slot.value);
			}
		}
	}

	/** A vector may ask for more numbers than there are. Then the last one goes on, only the fourth is 1. */
	private void upload(int at, int type, UniformValue value) {
		int size = value.size();
		int last = size - 1;
		switch (type) {
			case GL_FLOAT -> glProgramUniform1f(id, at, value.number(0));
			case GL_FLOAT_VEC2 -> glProgramUniform2f(id, at, value.number(0), value.number(Math.min(1, last)));
			case GL_FLOAT_VEC3 ->
				glProgramUniform3f(id, at, value.number(0), value.number(Math.min(1, last)), value.number(Math.min(2, last)));
			case GL_FLOAT_VEC4 -> glProgramUniform4f(id, at, value.number(0), value.number(Math.min(1, last)),
					value.number(Math.min(2, last)), size > 3 ? value.number(3) : 1);
			case GL_INT, GL_BOOL -> glProgramUniform1i(id, at, value.integer(0));
			case GL_INT_VEC2, GL_BOOL_VEC2 -> glProgramUniform2i(id, at, value.integer(0), value.integer(Math.min(1, last)));
			case GL_INT_VEC3, GL_BOOL_VEC3 ->
				glProgramUniform3i(id, at, value.integer(0), value.integer(Math.min(1, last)), value.integer(Math.min(2, last)));
			case GL_INT_VEC4, GL_BOOL_VEC4 -> glProgramUniform4i(id, at, value.integer(0), value.integer(Math.min(1, last)),
					value.integer(Math.min(2, last)), size > 3 ? value.integer(3) : 1);
			case GL_UNSIGNED_INT -> glProgramUniform1ui(id, at, value.integer(0));
			case GL_FLOAT_MAT3 -> {
				if (size == 9) {
					glProgramUniformMatrix3fv(id, at, false, value.floats);
				}
			}
			case GL_FLOAT_MAT4 -> {
				if (size == 16) {
					glProgramUniformMatrix4fv(id, at, false, value.floats);
				}
			}
			default -> {
			}
		}
	}

	void delete() {
		glDeleteProgram(id);
	}
}
