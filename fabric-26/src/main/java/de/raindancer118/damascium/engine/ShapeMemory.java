package de.raindancer118.damascium.engine;

import com.mojang.renderpearl.api.buffers.GpuBuffer;
import com.mojang.renderpearl.api.device.GpuDevice;
import de.raindancer118.damascium.vulkan.ComputeDevice;

/** What the graphics card knows of the {@link QuadShapes}: first the colours, then the shapes, and next to that the box of each. */
final class ShapeMemory implements AutoCloseable {
	/** Four colours each. */
	private static final int COLOR_TEXELS = 1 << 14;
	private static final int TEXEL_BYTES = 16;
	private static final long START = (long) COLOR_TEXELS * TEXEL_BYTES;
	private static final int BOX_BYTES = 8;
	private static final int FIRST = 1 << 14;
	private static final int USAGE = GpuBuffer.USAGE_UNIFORM_TEXEL_BUFFER | GpuBuffer.USAGE_COPY_SRC | GpuBuffer.USAGE_COPY_DST;

	private final GpuDevice device;
	/** Null if nobody looks for hidden quads, and then there are no boxes. */
	private final ComputeDevice card;
	private final Uploads uploads;
	private GpuBuffer buffer;
	private GpuBuffer boxes;
	private int room = FIRST;
	/** What is there already. */
	private QuadShapes current;
	private int shapes;
	private int colors;

	/** @param card null to go without boxes */
	ShapeMemory(GpuDevice device, ComputeDevice card, Uploads uploads) {
		this.device = device;
		this.card = card;
		this.uploads = uploads;
		buffer = create();
		try {
			boxes = createBoxes();
		} catch (RuntimeException failure) {
			buffer.close();
			throw failure;
		}
	}

	private GpuBuffer create() {
		return ComputeDevice.buffer(device, "Damascium shapes", USAGE, START + (long) room * Quads.BYTES);
	}

	private GpuBuffer createBoxes() {
		return card == null ? null : card.memory("Damascium shape boxes", (long) room * BOX_BYTES, GpuBuffer.USAGE_COPY_SRC);
	}

	/** Before the first quad that was packed with them is drawn. */
	void follow(QuadShapes all) {
		if (current != all) {
			current = all;
			shapes = 0;
			colors = 0;
		}
		int shapes = all.shapes();
		int colors = all.colors();
		if (shapes == this.shapes && colors == this.colors) {
			return;
		}
		if (shapes > room) {
			grow(shapes);
		}
		all.copyColors(this.colors, colors, (numbers, first, length, at) -> uploads.add(numbers, first, length, buffer, 4L * at));
		all.copyShapes(this.shapes, shapes, (numbers, first, length, at) -> {
			uploads.add(numbers, first, length, buffer, START + 4L * at);
			if (boxes != null) {
				addBoxes(numbers, first, length / Quads.INTS, at / Quads.INTS);
			}
		});
		this.shapes = shapes;
		this.colors = colors;
	}

	private void addBoxes(int[] numbers, int first, int count, int at) {
		int[] found = new int[2 * count];
		for (int i = 0; i < count; i++) {
			QuadShapes.box(numbers, first + i * Quads.INTS, found, 2 * i);
		}
		uploads.add(found, 0, found.length, boxes, (long) at * BOX_BYTES);
	}

	private void grow(int needed) {
		uploads.flush();
		room = needed + needed / 2;
		buffer = moved(buffer, create());
		if (boxes != null) {
			boxes = moved(boxes, createBoxes());
		}
	}

	private GpuBuffer moved(GpuBuffer from, GpuBuffer to) {
		device.createCommandEncoder().copyToBuffer(from.slice(), to.slice(0, from.size()));
		from.close();
		return to;
	}

	GpuBuffer buffer() {
		return buffer;
	}

	/** Two numbers for each shape, see {@link QuadShapes#box}. Another one once there are many more shapes. */
	GpuBuffer boxes() {
		return boxes;
	}

	@Override
	public void close() {
		buffer.close();
		if (boxes != null) {
			boxes.close();
		}
	}
}
