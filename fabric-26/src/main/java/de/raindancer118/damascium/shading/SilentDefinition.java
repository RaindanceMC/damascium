package de.raindancer118.damascium.shading;

import com.seibel.distanthorizons.api.interfaces.render.IDhApiRenderableBoxGroup;
import com.seibel.distanthorizons.api.interfaces.render.renderDef.AbstractDhApiRenderDefinition;
import com.seibel.distanthorizons.api.interfaces.render.renderDef.IDhApiGenericRenderer;
import com.seibel.distanthorizons.api.interfaces.render.renderDef.IDhApiMetaRenderer;
import com.seibel.distanthorizons.api.interfaces.render.renderDef.objects.IDhApiTerrainBufferContainer;
import com.seibel.distanthorizons.api.interfaces.render.renderDef.objects.IDhApiTerrainContainerUniformBufferWrapper;
import com.seibel.distanthorizons.api.methods.events.sharedParameterObjects.DhApiRenderParam;

/** Distant Horizons without anything that reaches the screen past the pack. */
final class SilentDefinition extends DistantDefinition {
	private static final Nothing NOTHING = new Nothing();

	/** Has no textures of its own, because everything ends up in those of the pack. */
	private static final class Nothing implements IDhApiMetaRenderer, IDhApiGenericRenderer, IDhApiTerrainContainerUniformBufferWrapper {
		@Override
		public void runRenderPassSetup(DhApiRenderParam values) {}

		@Override
		public void runRenderPassCleanup(DhApiRenderParam values) {}

		@Override
		public void copyToMcTexture(DhApiRenderParam values) {}

		@Override
		public void clearDhDepthAndColorTextures(DhApiRenderParam values) {}

		@Override
		public void preRender(DhApiRenderParam values) {}

		@Override
		public void render(DhApiRenderParam values, IDhApiRenderableBoxGroup boxes) {}

		@Override
		public void postRender(DhApiRenderParam values) {}

		@Override
		public void tryUpload(IDhApiTerrainBufferContainer section) {}

		@Override
		public void close() {}
	}

	SilentDefinition(AbstractDhApiRenderDefinition own) {
		super(own);
	}

	@Override
	public IDhApiMetaRenderer getMetaRenderer() {
		return NOTHING;
	}

	@Override
	public IDhApiGenericRenderer getGenericRenderer() {
		return NOTHING;
	}

	/** Places come with each picture, see {@link DistantRenderer}. */
	@Override
	public IDhApiTerrainContainerUniformBufferWrapper createLodContainerUniformWrapper() {
		return NOTHING;
	}
}
