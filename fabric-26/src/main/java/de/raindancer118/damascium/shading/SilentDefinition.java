package de.raindancer118.damascium.shading;

import com.seibel.distanthorizons.api.interfaces.render.renderDef.AbstractDhApiRenderDefinition;
import com.seibel.distanthorizons.api.interfaces.render.renderDef.IDhApiGenericRenderer;
import com.seibel.distanthorizons.api.interfaces.render.renderDef.IDhApiMetaRenderer;
import com.seibel.distanthorizons.api.interfaces.render.renderDef.objects.IDhApiGenericObjectVertexBufferContainer;
import com.seibel.distanthorizons.api.interfaces.render.renderDef.objects.IDhApiTerrainBufferContainer;
import com.seibel.distanthorizons.api.interfaces.render.renderDef.objects.IDhApiTerrainContainerUniformBufferWrapper;
import com.seibel.distanthorizons.api.methods.events.sharedParameterObjects.DhApiRenderParam;

/** Distant Horizons without anything that reaches the screen past the pack. */
final class SilentDefinition extends DistantDefinition {
	private static final Nothing NOTHING = new Nothing();
	private static final DistantBoxes BOXES = new DistantBoxes();

	/** Has no textures of its own, because everything ends up in those of the pack. */
	private static final class Nothing implements IDhApiMetaRenderer, IDhApiTerrainContainerUniformBufferWrapper {
		@Override
		public void runRenderPassSetup(DhApiRenderParam values) {}

		@Override
		public void runRenderPassCleanup(DhApiRenderParam values) {}

		@Override
		public void copyToMcTexture(DhApiRenderParam values) {}

		@Override
		public void clearDhDepthAndColorTextures(DhApiRenderParam values) {}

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
		return BOXES;
	}

	@Override
	public IDhApiGenericObjectVertexBufferContainer createGenericObjectVboContainer() {
		return new DistantBoxes.Group();
	}

	/** Places come with each picture, see {@link DistantRenderer}. */
	@Override
	public IDhApiTerrainContainerUniformBufferWrapper createLodContainerUniformWrapper() {
		return NOTHING;
	}
}
