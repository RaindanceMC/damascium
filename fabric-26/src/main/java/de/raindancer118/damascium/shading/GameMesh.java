package de.raindancer118.damascium.shading;

import static org.lwjgl.opengl.GL45C.*;

/**
 * What Minecraft is about to draw. Its vertex array is bound already.
 *
 * @param vertices the buffer with them, or whatever takes its place
 * @param mode how they are put together, for OpenGL
 * @param first the index that comes first
 * @param indices how many of them there are, or how many vertices without any
 * @param type of the indices, 0 without any
 * @param size of one index in bytes
 * @param base what is added to each index
 */
record GameMesh(int vertices, int mode, int first, int indices, int type, int size, int base, int instances) {
	/** @param from counted from the first index of the mesh */
	void draw(int from, int count) {
		if (type == 0) {
			glDrawArraysInstanced(mode, first + from, count, instances);
		} else {
			glDrawElementsInstancedBaseVertex(mode, count, type, (long) (first + from) * size, instances, base);
		}
	}
}
