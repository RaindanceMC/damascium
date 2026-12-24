package de.raindancer118.damascium.shading;

import com.seibel.distanthorizons.api.interfaces.render.renderDef.objects.IDhApiVertexBufferWrapper;
import de.raindancer118.damascium.engine.FarTerrain;
import java.nio.ByteBuffer;

/** What Distant Horizons takes for a buffer. {@link FarTerrain} keeps its faces in less space. */
final class DistantMesh implements IDhApiVertexBufferWrapper {
	private static final int CORNERS = 4;

	/** Null while there is nothing in it. */
	private FarTerrain.Mesh mesh;
	private int vertices;

	/** @return null if there is nothing to draw */
	FarTerrain.Mesh mesh() {
		return mesh;
	}

	@Override
	public void uploadVertexBuffer(ByteBuffer data, int vertices) {
		close();
		this.vertices = vertices;
		if (vertices > 0) {
			mesh = DistantRenderer.terrain().add(data, vertices / CORNERS);
		}
	}

	@Override
	public void uploadIndexBuffer(ByteBuffer data, int indices) {
		// Always two triangles in the same order for each face
	}

	@Override
	public int getVertexCount() {
		return vertices;
	}

	@Override
	public void close() {
		if (mesh != null) {
			DistantRenderer.terrain().remove(mesh);
			mesh = null;
			vertices = 0;
		}
	}
}
