package de.raindancer118.damascium.shading;

import com.seibel.distanthorizons.api.enums.config.EDhApiDepthDirection;
import com.seibel.distanthorizons.api.enums.config.EDhApiDepthRange;
import com.seibel.distanthorizons.api.enums.config.EDhApiRenderingApi;
import com.seibel.distanthorizons.api.enums.rendering.EDhApiTerrainVertexFormat;
import com.seibel.distanthorizons.api.interfaces.render.renderDef.*;
import com.seibel.distanthorizons.api.interfaces.render.renderDef.objects.*;

/** Distant Horizons as it is, but with the vertices and the depth that packs know, and without what they do themselves. */
final class DistantDefinition extends AbstractDhApiRenderDefinition {
	/** How Distant Horizons draws by itself. */
	final AbstractDhApiRenderDefinition own;

	DistantDefinition(AbstractDhApiRenderDefinition own) {
		this.own = own;
	}

	@Override
	public String getName() {
		return "Damascium";
	}

	@Override
	public EDhApiDepthDirection getDepthDirection() {
		return EDhApiDepthDirection.FORWARD_Z;
	}

	@Override
	public EDhApiTerrainVertexFormat getTerrainVertexFormat() {
		return EDhApiTerrainVertexFormat.POS_META_COLOR_MATERIAL_NORMAL_TEXTURE;
	}

	@Override
	public IDhApiSsaoRenderer getSsaoRenderer() {
		return values -> {};
	}

	@Override
	public IDhApiFogRenderer getFogRenderer() {
		return (values, fog) -> {};
	}

	@Override
	public IDhApiFarFadeRenderer getFarFadeRenderer() {
		return values -> {};
	}

	@Override
	public IDhApiAntiAliasRenderer getAntiAliasRenderer() {
		return values -> {};
	}

	@Override
	public IDhApiVanillaFadeRenderer getVanillaFadeRenderer() {
		return values -> {};
	}

	@Override
	public EDhApiDepthRange getDepthRange() {
		return own.getDepthRange();
	}

	@Override
	public EDhApiRenderingApi getRenderApi() {
		return own.getRenderApi();
	}

	@Override
	public boolean isNativeRenderer() {
		return own.isNativeRenderer();
	}

	@Override
	public IDhApiMetaRenderer getMetaRenderer() {
		return own.getMetaRenderer();
	}

	@Override
	public IDhApiTerrainRenderer getTerrainRenderer() {
		return own.getTerrainRenderer();
	}

	@Override
	public IDhApiDebugWireframeRenderer getDebugWireframeRenderer() {
		return own.getDebugWireframeRenderer();
	}

	@Override
	public IDhApiTestTriangleRenderer getTestTriangleRenderer() {
		return own.getTestTriangleRenderer();
	}

	@Override
	public IDhApiGenericRenderer getGenericRenderer() {
		return own.getGenericRenderer();
	}

	@Override
	public IDhApiBlockTextureAtlas getTextureAtlasWrapper() {
		return own.getTextureAtlasWrapper();
	}

	@Override
	public IDhApiVertexBufferWrapper createVboWrapper(String name) {
		return own.createVboWrapper(name);
	}

	@Override
	public IDhApiTerrainContainerUniformBufferWrapper createLodContainerUniformWrapper() {
		return own.createLodContainerUniformWrapper();
	}

	@Override
	public IDhApiGenericObjectVertexBufferContainer createGenericObjectVboContainer() {
		return own.createGenericObjectVboContainer();
	}
}
