package de.raindancer118.damascium.vulkan;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.mojang.renderpearl.api.buffers.GpuBuffer;
import com.mojang.renderpearl.api.device.BackendCreationException;
import com.mojang.renderpearl.api.device.GpuDevice;
import com.mojang.renderpearl.api.textures.GpuTexture;
import de.raindancer118.damascium.Game;
import java.util.List;
import java.util.Random;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Assumptions;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.lwjgl.system.MemoryUtil;

/** Runs on Mesa's software Vulkan, with the device Minecraft would create. */
class ComputeDeviceTest {
	private static final int READ = GpuBuffer.USAGE_MAP_READ | GpuBuffer.USAGE_COPY_DST;

	private static GpuDevice device;
	private static ComputeDevice card;
	/** The loader tells which drivers it leaves out. */
	private static List<String> before;

	@BeforeAll
	static void open() throws BackendCreationException {
		device = Software.open();
		card = ComputeDevice.of(device);
		assertNotNull(card);
		before = device.getLastDebugMessages();
	}

	/** What the validation layers say, if they are installed. */
	@AfterEach
	void nothingToComplainAbout() {
		assertEquals(before, device.getLastDebugMessages());
	}

	@Test
	void writesAndReadsBack() {
		var kernel = card.kernel("count", """
				layout(local_size_x = 16) in;
				layout(std430, binding = 0) writeonly buffer Numbers { uint numbers[]; };
				layout(push_constant) uniform Push { uint factor; uint more; };
				void main() {
					numbers[gl_GlobalInvocationID.x] = gl_GlobalInvocationID.x * factor + more;
				}
				""", 8, ComputeShader.Slot.STORAGE);
		try (var numbers = card.memory("numbers", 4 * 1024, GpuBuffer.USAGE_COPY_SRC);
				var back = device.createBuffer(() -> "back", READ, 4 * 1024);
				var bound = kernel.with(numbers)) {
			var work = card.work();
			work.run(bound, 64, 1, 1, 3, 7);
			work.barrier();
			work.copy(numbers, 0, back, 0, 4 * 1024);
			work.finish();
			var found = Software.read(back, 1024);
			for (int i = 0; i < 1024; i++) {
				assertEquals(3 * i + 7, found[i]);
			}
		} finally {
			kernel.close();
		}
	}

	/** A driver that does not tell must not stop anything, and OpenGL is asked elsewhere. On a busy machine there may be nothing left. */
	@Test
	void knowsItsMemory() {
		var memory = card.memory();
		if (memory != null && memory.all() > 0) {
			assertTrue(memory.free() >= 0 && memory.free() <= memory.all(), memory::toString);
		} else if (memory != null) {
			assertEquals(Long.MAX_VALUE, memory.free());
		}
	}

	/** Vulkan and OpenGL say it in different ways. Whoever can do without the buffer goes on, everything else stays an error. */
	@Test
	void tellsThatTheCardIsFull() {
		var refusal = assertThrows(RuntimeException.class, () -> card.memory("huge", 1L << 50, GpuBuffer.USAGE_COPY_SRC));
		// OpenGL notes it as well
		before = device.getLastDebugMessages();
		ComputeDevice.requireFull(refusal);
		var other = new IllegalStateException("A buffer that is gone");
		assertSame(other, assertThrows(IllegalStateException.class, () -> ComputeDevice.requireFull(other)));
		assertThrows(IllegalArgumentException.class, () -> ComputeDevice.requireFull(new IllegalArgumentException()));
		writesAndReadsBack();
	}

	/** Minecraft would begin with 32 MB for each kind of memory and go on to 256. */
	@Test
	void takesLittleAhead() {
		try (var small = device.createBuffer(() -> "small", GpuBuffer.USAGE_COPY_DST, 1 << 20)) {
			assertTrue(Software.taken() >= small.size());
			assertTrue(Software.empty() < 24 << 20, () -> Software.empty() + " bytes for nobody");
		}
	}

	/** The first kernel decides how much the second one has to do, as cull does for pick. */
	@Test
	void oneKernelTellsTheNext() {
		var first = card.kernel("tell", """
				layout(local_size_x = 1) in;
				layout(std430, binding = 0) buffer Groups { uint groups[4]; };
				layout(std140, binding = 1) uniform Frame { uvec4 wanted; };
				void main() {
					groups[0] = wanted.y;
					groups[1] = 1u;
					groups[2] = 1u;
					groups[3] += wanted.z;
				}
				""", 0, ComputeShader.Slot.STORAGE, ComputeShader.Slot.UNIFORM);
		var second = card.kernel("told", """
				layout(local_size_x = 1) in;
				layout(std430, binding = 0) readonly buffer Groups { uint groups[4]; };
				layout(std430, binding = 1) buffer Numbers { uint numbers[]; };
				void main() {
					numbers[gl_GlobalInvocationID.x] += groups[3];
				}
				""", 0, ComputeShader.Slot.STORAGE, ComputeShader.Slot.STORAGE);
		var values = MemoryUtil.memAlloc(16);
		try (var groups = card.memory("groups", 16, Game.USAGE_DRAWS);
				var frame = card.memory("frame", 16, GpuBuffer.USAGE_UNIFORM);
				var numbers = card.memory("numbers", 4 * 32, GpuBuffer.USAGE_COPY_SRC);
				var back = device.createBuffer(() -> "back", READ, 4 * 32);
				var tell = first.with(groups, frame);
				var told = second.with(groups, numbers)) {
			values.putInt(0).putInt(9).putInt(5).putInt(0).flip();
			var work = card.work();
			work.write(frame, 0, values);
			work.fill(groups, 0, 16, 1);
			work.fill(numbers, 0, 4 * 32, 100);
			work.barrier();
			work.run(tell, 1, 1, 1);
			work.barrier();
			work.runAsTold(told, groups, 0);
			work.barrier();
			work.copy(numbers, 0, back, 0, 4 * 32);
			work.finish();
			var found = Software.read(back, 32);
			for (int i = 0; i < 32; i++) {
				assertEquals(i < 9 ? 106 : 100, found[i], "number " + i);
			}
		} finally {
			MemoryUtil.memFree(values);
			first.close();
			second.close();
		}
	}

	/** The way to what a render pass left in the depth buffer. Bindings may have gaps. */
	@Test
	void readsDepth() {
		var kernel = card.kernel("depths", """
				layout(local_size_x = 8, local_size_y = 8) in;
				layout(binding = 1) uniform sampler2D Picture;
				layout(std430, binding = 3) writeonly buffer Numbers { float numbers[]; };
				void main() {
					ivec2 at = ivec2(gl_GlobalInvocationID.xy);
					vec4 around = textureGather(Picture, (vec2(at) + 1.0) / vec2(textureSize(Picture, 0)));
					numbers[at.y * 8 + at.x] = min(min(around.x, around.y), min(around.z, around.w)) + texelFetch(Picture, at, 0).r;
				}
				""", 0, ComputeShader.Slot.NONE, ComputeShader.Slot.PICTURE, ComputeShader.Slot.NONE, ComputeShader.Slot.STORAGE);
		try (var depth = device.createTexture(() -> "depth",
				GpuTexture.USAGE_RENDER_ATTACHMENT | GpuTexture.USAGE_TEXTURE_BINDING | GpuTexture.USAGE_COPY_DST,
				Software.DEPTH, 8, 8, 1, 1);
				var view = device.createTextureView(depth);
				var numbers = card.memory("numbers", 4 * 64, GpuBuffer.USAGE_COPY_SRC);
				var back = device.createBuffer(() -> "back", READ, 4 * 64);
				var bound = kernel.with(null, view, null, numbers)) {
			device.createCommandEncoder().clearDepthTexture(depth, 0.375);
			var work = card.work();
			work.run(bound, 1, 1, 1);
			work.barrier();
			work.copy(numbers, 0, back, 0, 4 * 64);
			work.finish();
			for (int found : Software.read(back, 64)) {
				assertEquals(0.75F, Float.intBitsToFloat(found), 1e-6F);
			}
		} finally {
			kernel.close();
		}
	}

	@Test
	void knowsItsLimits() {
		assertTrue(card.subpixelBits() >= 4);
		assertTrue(card.largestStorage() >= 1 << 27);
	}

	/** Buffers and kernels go while a frame that uses them is still on its way. */
	@Test
	void replacesWhatIsInUse() {
		try (var back = device.createBuffer(() -> "back", READ, 4 * 64)) {
			for (int frame = 0; frame < 8; frame++) {
				var kernel = card.kernel("frame", """
						layout(local_size_x = 64) in;
						layout(std430, binding = 0) writeonly buffer Numbers { uint numbers[]; };
						layout(push_constant) uniform Push { uint frame; };
						void main() {
							numbers[gl_GlobalInvocationID.x] = frame;
						}
						""", 4, ComputeShader.Slot.STORAGE);
				try (var numbers = card.memory("numbers", 4 * 64, GpuBuffer.USAGE_COPY_SRC); var bound = kernel.with(numbers)) {
					var work = card.work();
					work.run(bound, 1, 1, 1, frame);
					work.barrier();
					work.copy(numbers, 0, back, 0, 4 * 64);
					work.finish();
				}
				kernel.close();
				Software.submit();
			}
			assertEquals(7, Software.read(back, 64)[63]);
		}
	}

	/** They come and go while frames are still on their way, and the rest keeps its content. See docs/PROOF.md, lemma 45. */
	@Test
	void pagesComeAndGo() {
		Assumptions.assumeTrue(card.hasPages());
		int most = 64;
		int each = 1 << 20;
		var random = new Random(1);
		var expected = new int[most];
		int filled = 0;
		try (var pages = card.pages("pages", (long) most * each, GpuBuffer.USAGE_COPY_SRC);
				var back = device.createBuffer(() -> "back", READ, 4 * most)) {
			for (int round = 1; round <= 200; round++) {
				int wanted = 1 + random.nextInt(most);
				var work = card.work();
				if (wanted > filled) {
					assertTrue(ComputeDevice.reach(pages, (long) wanted * each));
					for (int i = filled; i < wanted; i++) {
						expected[i] = 1000 * round + i;
						work.fill(pages, (long) i * each, each, expected[i]);
					}
					work.barrier();
				} else {
					ComputeDevice.shrink(pages, (long) wanted * each);
				}
				filled = wanted;
				for (int i = 0; i < filled; i++) {
					work.copy(pages, (long) (i + 1) * each - 4, back, 4 * i, 4);
				}
				work.finish();
				if (random.nextBoolean()) {
					Software.submit();
				}
				if (round % 8 == 0) {
					var found = Software.read(back, most);
					for (int i = 0; i < filled; i++) {
						assertEquals(expected[i], found[i], "round " + round + ", " + i);
					}
				}
			}
			ComputeDevice.shrink(pages, 0);
			for (int frame = 0; frame < 4; frame++) {
				Software.submit();
			}
			assertEquals(0, ComputeDevice.filled(pages));
		}
	}

	/** The driver would crash instead. */
	@Test
	void refusesWhatIsGone() {
		try (var to = card.memory("numbers", 16, GpuBuffer.USAGE_COPY_SRC)) {
			var gone = Software.gone();
			assertThrows(IllegalStateException.class, () -> card.work().copy(gone.buffer(), gone.offset(), to, 0, 16));
		}
	}

	@Test
	void saysWhatDoesNotCompile() {
		var failure = assertThrows(IllegalStateException.class, () -> card.kernel("broken", "void main() { nothing(); }", 0));
		assertTrue(failure.getMessage().startsWith("broken"), failure.getMessage());
		// OpenGL reports it there too, and that is all it may report
		var said = device.getLastDebugMessages();
		assertTrue(said.stream().allMatch(message -> before.contains(message) || message.contains("nothing")), said.toString());
		before = said;
	}
}
