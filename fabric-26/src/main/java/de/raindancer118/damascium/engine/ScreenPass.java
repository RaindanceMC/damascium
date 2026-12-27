package de.raindancer118.damascium.engine;

import com.mojang.blaze3d.pipeline.RenderPipeline;
import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.renderpearl.api.GpuFormat;
import com.mojang.renderpearl.api.buffers.GpuBufferSlice;
import com.mojang.renderpearl.api.commands.RenderPass;
import com.mojang.renderpearl.api.pipeline.BindGroupLayout;
import com.mojang.renderpearl.api.pipeline.BlendFunction;
import com.mojang.renderpearl.api.pipeline.ColorTargetState;
import com.mojang.renderpearl.api.pipeline.PrimitiveTopology;
import com.mojang.renderpearl.api.pipeline.RenderPassLayout;
import com.mojang.renderpearl.api.pipeline.UniformType;
import com.mojang.renderpearl.api.textures.FilterMode;
import com.mojang.renderpearl.api.textures.GpuSampler;
import com.mojang.renderpearl.api.textures.GpuTextureView;
import de.raindancer118.damascium.Game;
import java.util.Optional;
import net.minecraft.client.renderer.BindGroupLayouts;
import net.minecraft.resources.Identifier;

/** A shader that draws over a whole picture. It gets the numbers of the {@link Mood} and some other pictures. */
final class ScreenPass {
	/** Places the corners around the picture and knows nothing about the world. */
	static final String COVER = "cover";

	/** Another picture, and what happens between its pixels and beyond its edges. */
	record Read(GpuTextureView picture, GpuSampler sampler) {
		static Read smooth(GpuTextureView picture) {
			return new Read(picture, RenderSystem.getSamplerCache().getClampToEdge(FilterMode.LINEAR));
		}

		static Read exact(GpuTextureView picture) {
			return new Read(picture, RenderSystem.getSamplerCache().getClampToEdge(FilterMode.NEAREST));
		}

		/** Begins again behind each edge, and has mipmaps. */
		static Read endless(GpuTextureView picture) {
			return new Read(picture, RenderSystem.getSamplerCache().getRepeat(FilterMode.LINEAR, true));
		}
	}

	private final String name;
	private final RenderPipeline pipeline;
	private final RenderPassLayout layout;
	private final String[] pictures;
	private final boolean hasNumbers;

	/**
	 * @param corners the shader that places the corners, {@link #COVER} or one that asks for the projection
	 * @param blending null to replace what is there
	 * @param to what it draws on
	 * @param pictures what the shader calls those that it reads
	 */
	ScreenPass(String corners, String name, BlendFunction blending, GpuFormat to, String... pictures) {
		this(true, corners, name, blending, to, pictures);
	}

	/** One that covers the picture and has no use for the numbers of the {@link Mood}, which are not there with a shader pack. */
	static ScreenPass plain(String name, GpuFormat to, String... pictures) {
		return new ScreenPass(false, COVER, name, null, to, pictures);
	}

	private ScreenPass(boolean hasNumbers, String corners, String name, BlendFunction blending, GpuFormat to, String... pictures) {
		this.hasNumbers = hasNumbers;
		this.name = "Damascium " + name;
		this.pictures = pictures;
		layout = RenderPassLayout.simple(this.name, to);
		var inputs = BindGroupLayout.builder();
		if (hasNumbers) {
			inputs.withUniform(Mood.NUMBERS, UniformType.UNIFORM_BUFFER);
		}
		for (var picture : pictures) {
			inputs.withUniform(picture, UniformType.COMBINED_IMAGE_SAMPLER);
		}
		var builder = RenderPipeline.builder().withLocation(shader(name)).withVertexShader(shader(corners)).withFragmentShader(shader(name))
				.withBindGroupLayout(inputs.build())
				.withShaderDefine("SKY", Game.NEAR_IS_LARGE ? 0 : 1).withPrimitiveTopology(PrimitiveTopology.TRIANGLES)
				.withColorTargetState(new ColorTargetState(Optional.ofNullable(blending), ColorTargetState.WRITE_ALL));
		pipeline = corners.equals(COVER) ? builder.build() : builder.withBindGroupLayout(BindGroupLayouts.PROJECTION).build();
	}

	private static Identifier shader(String name) {
		return Identifier.fromNamespaceAndPath("damascium", "core/" + name);
	}

	/**
	 * Not while another pass is open.
	 * @param numbers null for a {@link #plain} one
	 */
	void draw(GpuTextureView to, GpuBufferSlice numbers, Read... from) {
		try (var pass = RenderSystem.getDevice().createCommandEncoder().createRenderPass(() -> name, layout, to)) {
			RenderSystem.bindDefaultUniforms(pass);
			drawIn(pass, numbers, from);
		}
	}

	/** @param pass of somebody else, who has set the projection */
	void drawIn(RenderPass pass, GpuBufferSlice numbers, Read... from) {
		pass.setPipeline(RenderSystem.getCompiledPipeline(pipeline, pass.activeSubpass()));
		if (hasNumbers) {
			pass.setUniform(Mood.NUMBERS, numbers);
		}
		for (int i = 0; i < from.length; i++) {
			pass.setUniform(pictures[i], from[i].picture, from[i].sampler);
		}
		pass.draw(3, 1, 0, 0);
	}
}
