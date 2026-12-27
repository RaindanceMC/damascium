package de.raindancer118.damascium;

import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.blaze3d.vertex.QuadInstance;
import com.mojang.renderpearl.api.buffers.GpuBufferSlice;
import com.mojang.renderpearl.api.device.GpuDevice;
import com.mojang.renderpearl.api.pipeline.PrimitiveTopology;
import com.mojang.renderpearl.api.textures.GpuTextureView;
import com.mojang.serialization.Codec;
import de.raindancer118.damascium.vulkan.ComputeDevice;
import java.util.List;
import java.util.function.BooleanSupplier;
import net.minecraft.client.Minecraft;
import net.minecraft.client.OptionInstance;
import net.minecraft.client.Options;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.input.KeyEvent;
import net.minecraft.client.renderer.GameRenderer;
import net.minecraft.client.renderer.texture.TextureAtlas;
import net.minecraft.client.renderer.texture.TextureManager;
import net.minecraft.client.resources.model.geometry.BakedQuad;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.util.Util;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.block.state.BlockState;
import org.joml.Matrix4f;
import org.lwjgl.opengl.GL33C;

/**
 * What other versions of Minecraft do in another way or call by another name, as far as one line is enough. Each of them has its own in
 * older/.
 */
public final class Version {
	/** Which corner of a liquid's surface Minecraft starts its back with, going around the other way. */
	public static final int BACK = 0;
	/** Whether Minecraft shows a late picture at once with vsync, so that nobody has to ask for it. */
	public static final boolean ADAPTS_ITSELF = false;
	/** Whether a section counts every fluid as one that random ticks change, and not only those that are. */
	public static final boolean COUNTS_CALM_FLUIDS = false;

	private static int texels;

	private Version() {}

	/** Minecraft keeps the corners as they are. */
	public static float stored(float position) {
		return position;
	}

	/** @return the colour of a corner, with how bright it is in the highest byte. Here the colour is as dark as that already */
	public static int color(QuadInstance look, int corner) {
		return look.getColor(corner) | 0xFF000000;
	}

	/** @return whether Minecraft trusts the graphics card with draws from a buffer. Only its LevelRenderer asks for that */
	public static boolean drawsIndirectly() {
		var card = RenderSystem.getDevice().getDeviceInfo();
		return card.limits().maxDrawIndirectDrawCount() > 0 && card.features().nonZeroFirstInstance()
				&& !card.hintsAndWorkarounds().multiDrawIndirectHasKnownIssues();
	}

	/** @return the graphics card and what talks to it, for the log */
	public static String card(GpuDevice device) {
		var info = device.getDeviceInfo();
		return info.name() + ", " + info.backendName() + " " + info.driverInfo();
	}

	/** @return how many values a shader can read from one buffer */
	public static int texels(GpuDevice device) {
		var card = ComputeDevice.of(device);
		if (card != null) {
			return card.texels();
		}
		// Later others ask as well, where no OpenGL is
		return texels == 0 ? texels = GL33C.glGetInteger(GL33C.GL_MAX_TEXTURE_BUFFER_SIZE) : texels;
	}

	public static GpuTextureView blocks(TextureManager textures) {
		return textures.getTexture(TextureAtlas.LOCATION_BLOCKS).getTextureView();
	}

	/** @param others only offered while the condition is true */
	public static <T> OptionInstance.ValueSet<T> choices(List<T> usual, List<T> others, BooleanSupplier condition, Codec<T> codec) {
		return new OptionInstance.AltEnum<>(usual, others, condition, OptionInstance::set, codec);
	}

	/** What the shaders need to know about a view of the terrain. */
	public static GpuBufferSlice transform(Matrix4f view, int atlasWidth, int atlasHeight) {
		return RenderSystem.getDynamicUniforms().writeTerrainTransform(view, atlasWidth, atlasHeight);
	}

	/** Makes sure there are enough numbers for the corners of quads. */
	public static void number(int indices) {
		RenderSystem.getSequentialBuffer(PrimitiveTopology.QUADS).requestIndexCount(indices);
	}

	/** @return how long a new section takes to appear, in milliseconds */
	public static long fade(Options options) {
		return Util.toMillis(options.chunkSectionFadeInTime().get());
	}

	/** @return whether what is behind has to be drawn first, because nobody sorts it out later */
	public static boolean drawsFarFirst(GameRenderer renderer) {
		return !renderer.useImprovedTransparency();
	}

	/** @return whether corners get light past this block */
	public static boolean letsLightBy(BlockState state, BlockGetter level, BlockPos pos) {
		return state.isLightPermeable();
	}

	/** @return whether that is so in every place, as far as anybody knows */
	public static boolean isSameEverywhere(BlockState state) {
		return true;
	}

	/** @return which side a quad is as bright as */
	public static Direction brightAs(BakedQuad quad) {
		var other = quad.materialInfo().shadeDirectionOverride();
		return other == null ? quad.direction() : other;
	}

	/** @return whether a new section is there at once, because it is that close to the camera. The shader takes care of it here */
	public static boolean appearsAtOnce(double distanceSquared) {
		return false;
	}

	/** The system only says what somebody writes while a screen wants to know. */
	public static void takeText(Minecraft game, Screen screen, boolean isWanted) {
		game.onTextInputFocusChange(screen, isWanted);
	}

	/** @return whether this means to take something back */
	public static boolean isUndo(KeyEvent key) {
		return key.shortcutKey() == 'z' && key.hasControlDownWithQuirk();
	}
}
