package de.raindancer118.damascium.vulkan;

import com.mojang.renderpearl.api.buffers.GpuBuffer;
import java.nio.ByteBuffer;

/**
 * Something for the graphics card to do between two render passes. Steps may overlap unless there is a {@link #barrier} between them. The
 * first one waits for what Minecraft did before, and what Minecraft does next waits for the last one.
 */
public abstract class ComputeCommands {
	public abstract void run(ComputeShader.Bound kernel, int x, int y, int z, int... pushed);

	/** @param groups three numbers at the offset say how much there is to do, needs {@link GpuBuffer#USAGE_INDIRECT_PARAMETERS} */
	public abstract void runAsTold(ComputeShader.Bound kernel, GpuBuffer groups, long offset, int... pushed);

	/** For the few values of a frame: at most 64 KiB, in whole numbers of four bytes. */
	public abstract void write(GpuBuffer to, long offset, ByteBuffer data);

	public abstract void fill(GpuBuffer buffer, long offset, long length, int value);

	public abstract void copy(GpuBuffer from, long fromOffset, GpuBuffer to, long toOffset, long length);

	/** The steps after this see what the ones before wrote. */
	public abstract void barrier();

	/** Puts everything in line. Not while a render pass is open. */
	public abstract void finish();
}
