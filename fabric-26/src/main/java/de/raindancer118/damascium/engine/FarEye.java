package de.raindancer118.damascium.engine;

import com.mojang.renderpearl.api.textures.GpuTextureView;
import de.raindancer118.damascium.Version;
import net.minecraft.client.Minecraft;
import net.minecraft.core.SectionPos;

/** What far terrain asks the running game for, which tests do not have. */
interface FarEye {
	FarEye GAME = new FarEye() {
		@Override
		public int height() {
			return Minecraft.getInstance().gameRenderer.mainRenderTarget().height;
		}

		@Override
		public int nearBlocks() {
			return Minecraft.getInstance().options.getEffectiveRenderDistance() * SectionPos.SECTION_SIZE;
		}

		@Override
		public boolean isPaused() {
			return Minecraft.getInstance().isPaused();
		}

		@Override
		public GpuTextureView atlas() {
			return Version.blocks(Minecraft.getInstance().getTextureManager());
		}
	};

	/** @return of the picture, in pixels */
	int height();

	/** @return how far away the terrain nearby ends */
	int nearBlocks();

	/** @return whether the waves stand still */
	boolean isPaused();

	/** @return the textures of all blocks */
	GpuTextureView atlas();
}
