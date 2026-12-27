package de.raindancer118.damascium.duel;

import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.renderpearl.api.buffers.GpuBuffer;
import com.mojang.renderpearl.api.commands.GpuFence;
import de.raindancer118.damascium.vulkan.ComputeDevice;
import java.util.ArrayDeque;
import java.util.function.Consumer;

/** Numbers on their way back from the graphics card. */
final class FromCard {
	private record Waiting(GpuBuffer back, GpuFence fence, Consumer<int[]> then) {}

	private static final ArrayDeque<Waiting> ALL = new ArrayDeque<>();

	private FromCard() {}

	/** @return null if the graphics card cannot do it */
	static ComputeDevice open() {
		var device = RenderSystem.getDevice();
		var card = ComputeDevice.of(device);
		return card == null ? ComputeDevice.forPacks(device) : card;
	}

	/** @param then gets the numbers some frames later, as they are now */
	static void read(GpuBuffer from, long bytes, Consumer<int[]> then) {
		var device = RenderSystem.getDevice();
		var back = device.createBuffer(() -> "Duel numbers", GpuBuffer.USAGE_MAP_READ | GpuBuffer.USAGE_COPY_DST, bytes);
		var work = open().work();
		work.barrier();
		work.copy(from, 0, back, 0, bytes);
		work.finish();
		ALL.add(new Waiting(back, device.createCommandEncoder().createFence(), then));
	}

	/** After each frame. */
	static void handOver() {
		while (!ALL.isEmpty() && ALL.peek().fence.awaitCompletion(0)) {
			var next = ALL.poll();
			var numbers = Here.numbers(next.back);
			next.fence.close();
			next.back.close();
			next.then.accept(numbers);
		}
	}
}
