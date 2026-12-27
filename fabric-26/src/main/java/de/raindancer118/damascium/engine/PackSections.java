package de.raindancer118.damascium.engine;

import com.mojang.renderpearl.api.buffers.GpuBuffer;
import com.mojang.renderpearl.api.commands.RenderPass;
import com.mojang.renderpearl.api.pipeline.IndexType;
import com.mojang.renderpearl.api.textures.GpuSampler;
import com.mojang.renderpearl.api.textures.GpuTextureView;
import de.raindancer118.damascium.shading.GameDraw;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.chunk.ChunkSectionLayer;
import net.minecraft.client.renderer.chunk.ChunkSectionLayerGroup;
import net.minecraft.client.renderer.chunk.ChunkSectionsToRender;
import net.minecraft.client.renderer.oit.OitStage;

/**
 * Takes the place of the terrain while a shader pack draws it. {@link PackTerrain} is only ready once the pack knows how the picture looks.
 */
public final class PackSections extends ChunkSectionsToRender {
	public PackSections() {
		super(null, 0);
	}

	@Override
	public void renderGroup(ChunkSectionLayerGroup group, RenderPass pass, GpuSampler sampler, GpuTextureView atlas,
			ImprovedFogTextures fog,
			boolean wireframe, boolean hasWaterMask) {
		var terrain = PackTerrain.current();
		if (terrain != null) {
			terrain.draw(group);
			GameDraw.forget();
		}
	}

	@Override
	protected void render(ChunkSectionLayer layer, RenderPass pass, GpuBuffer indices, IndexType indexType, boolean improvedFog,
			boolean cloudsInFog, boolean wireframe, OitStage stage, boolean hasWaterMask) {}
}
