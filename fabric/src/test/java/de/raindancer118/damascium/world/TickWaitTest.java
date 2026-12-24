package de.raindancer118.damascium.world;

import static org.junit.jupiter.api.Assertions.assertTrue;

import com.google.common.collect.ImmutableList;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.Executors;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.concurrent.locks.LockSupport;
import net.minecraft.Util;
import net.minecraft.core.BlockPos;
import net.minecraft.core.SectionPos;
import net.minecraft.server.level.ChunkTaskPriorityQueueSorter;
import net.minecraft.server.level.ThreadedLevelLightEngine;
import net.minecraft.util.thread.ProcessorMailbox;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.LevelHeightAccessor;
import net.minecraft.world.level.LightLayer;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.chunk.LightChunk;
import net.minecraft.world.level.chunk.LightChunkGetter;
import net.minecraft.world.level.lighting.LayerLightSectionStorage;
import net.minecraft.world.level.material.FluidState;
import net.minecraft.world.level.material.Fluids;
import org.junit.jupiter.api.Test;

class TickWaitTest {
	private static final long NEVER = TimeUnit.MINUTES.toNanos(1);

	private record Empty(LevelHeightAccessor height) implements BlockGetter, LightChunkGetter {
		@Override
		public BlockEntity getBlockEntity(BlockPos pos) {
			return null;
		}

		@Override
		public BlockState getBlockState(BlockPos pos) {
			return Blocks.AIR.defaultBlockState();
		}

		@Override
		public FluidState getFluidState(BlockPos pos) {
			return Fluids.EMPTY.defaultFluidState();
		}

		@Override
		public int getHeight() {
			return height.getHeight();
		}

		@Override
		public int getMinBuildHeight() {
			return height.getMinBuildHeight();
		}

		@Override
		public LightChunk getChunkForLighting(int x, int z) {
			return null;
		}

		@Override
		public BlockGetter getLevel() {
			return this;
		}
	}

	@Test
	void sleepsUntilTheTickButNeverForLong() {
		long start = System.nanoTime();
		TickWait.sleepUntil(Util.getNanos() - 1);
		TickWait.sleepUntil(Util.getNanos() + 2_000_000);
		assertTrue(System.nanoTime() - start < NEVER / 2);
		start = System.nanoTime();
		TickWait.sleepUntil(Util.getNanos() + NEVER);
		assertTrue(System.nanoTime() - start < NEVER / 2);
	}

	/** In the game Minecraft's clock begins with the window. Taken for the one of Java, every tick would be long over. */
	@Test
	void sleepsByTheClockOfMinecraft() {
		var before = Util.timeSource;
		long launch = System.nanoTime();
		Util.timeSource = () -> System.nanoTime() - launch;
		try {
			long slept = 0;
			// Threads may wake up for no reason
			for (int i = 0; i < 20; i++) {
				long start = System.nanoTime();
				TickWait.sleepUntil(Util.getNanos() + 2_000_000);
				slept = Math.max(slept, System.nanoTime() - start);
			}
			assertTrue(slept >= 1_900_000, "slept only " + slept + " ns");
		} finally {
			Util.timeSource = before;
		}
	}

	/** The one who waits only looks again when somebody wakes it, and still every update runs at once. */
	@Test
	void lightWakesWhoeverLooksAfterIt() throws InterruptedException {
		var pool = Executors.newFixedThreadPool(2);
		var mailbox = ProcessorMailbox.<Runnable>create(pool, "light");
		var sorter = new ChunkTaskPriorityQueueSorter(ImmutableList.of(mailbox), pool, Integer.MAX_VALUE);
		var light = new ThreadedLevelLightEngine(new Empty(Chunks.HEIGHT), null, true, mailbox, sorter.getProcessor(mailbox, false));
		var ready = new CountDownLatch(1);
		var looks = new AtomicInteger();
		var server = Thread.ofPlatform().daemon().start(() -> {
			while (!Thread.currentThread().isInterrupted()) {
				looks.incrementAndGet();
				light.tryScheduleUpdate();
				ready.countDown();
				LockSupport.parkNanos(NEVER);
			}
		});
		ready.await();
		for (int i = 0; i < 300; i++) {
			boolean isEmpty = i % 2 != 0;
			light.updateSectionStatus(SectionPos.of(0, 0, 0), isEmpty);
			long start = System.nanoTime();
			while (light.getDebugSectionType(LightLayer.BLOCK,
					SectionPos.of(0, 0, 0)) == LayerLightSectionStorage.SectionType.EMPTY != isEmpty) {
				assertTrue(System.nanoTime() - start < NEVER / 6, "nobody woke the server for number " + i);
				Thread.onSpinWait();
			}
		}
		server.interrupt();
		server.join();
		pool.shutdown();
		assertTrue(looks.get() > 1);
	}
}
