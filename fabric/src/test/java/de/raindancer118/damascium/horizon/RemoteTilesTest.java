package de.raindancer118.damascium.horizon;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import de.raindancer118.damascium.horizon.TileMessage.Answer;
import de.raindancer118.damascium.horizon.TileMessage.Question;
import it.unimi.dsi.fastutil.longs.LongArrayList;
import java.util.HashMap;
import java.util.Map;
import java.util.Random;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.LinkedBlockingQueue;
import java.util.concurrent.TimeUnit;
import java.util.function.Function;
import net.minecraft.core.Registry;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.biome.Biome;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.Timeout;

@Timeout(20)
class RemoteTilesTest {
	private static final ResourceLocation WORLD = ResourceLocation.withDefaultNamespace("overworld");
	private static final long SECOND = TimeUnit.SECONDS.toNanos(1);
	private static final long TILE = TileKey.of(3, -2, 5);

	private static Registry<Biome> biomes;

	private final Random random = new Random(91);
	private final Map<Long, Columns> disk = new HashMap<>();
	private final LinkedBlockingQueue<Question> questions = new LinkedBlockingQueue<>();
	private RemoteTiles remote;
	private final TileKeeper keeper = new TileKeeper(new TileData.Storage() {
		@Override
		public Columns read(long tile) {
			return disk.get(tile);
		}

		@Override
		public void write(long tile, Columns columns) {
			disk.put(tile, columns);
		}
	}, null, null, new ChunkPos(0, 0), new Cells(1, 1), true, 0, tile -> remote.changed(tile), null);

	RemoteTilesTest() {
		remote = new RemoteTiles(questions::add, WORLD, biomes, keeper);
	}

	@BeforeAll
	static void minecraft() {
		biomes = AllBiomes.load(false);
	}

	@AfterEach
	void close() {
		keeper.close();
	}

	private Columns tile() {
		var plain = Cells.columns(random, TileKey.SIDE, 30);
		var to = new Columns.Writer(TileKey.SIDE);
		for (int column = 0; column < TileKey.SIDE * TileKey.SIDE; column++) {
			for (int i = plain.first(column); i < plain.end(column); i++) {
				to.add(plain.run(i));
			}
			to.endColumn(random.nextInt(4));
		}
		return to.finish();
	}

	private <T> T now(Function<TileData, T> task) {
		var result = new CompletableFuture<T>();
		keeper.now(data -> result.complete(task.apply(data)));
		return result.join();
	}

	private Question ask(long now, long... tiles) throws InterruptedException {
		remote.ask(new LongArrayList(tiles), now);
		return questions.poll(5, TimeUnit.SECONDS);
	}

	private Answer answer(Columns columns) {
		var named = NamedTile.of(columns, biomes);
		return new Answer(WORLD, TILE, named.version(), named);
	}

	@Test
	void takesWhatItHasAskedFor() throws InterruptedException {
		var question = ask(SECOND, TILE);
		assertArrayEquals(new long[] {TILE}, question.tiles());
		assertArrayEquals(new int[] {0}, question.versions());
		assertFalse(remote.hasAnswered());
		var tile = tile();
		remote.take(answer(tile));
		assertEquals(tile, now(data -> data.get(TILE)));
		assertTrue(remote.hasAnswered());
		assertArrayEquals(new int[] {answer(tile).version()}, ask(100 * SECOND, TILE).versions());
	}

	/** Otherwise any server could fill up the disk, or name levels that there are no files for. */
	@Test
	void leavesOutWhatNobodyHasAskedFor() throws InterruptedException {
		var columns = answer(tile()).columns();
		remote.take(new Answer(WORLD, TileKey.of(15, 0, 0), 1, columns));
		remote.take(new Answer(WORLD, TILE, 1, columns));
		assertNull(now(data -> data.get(TILE)));
		ask(SECOND, TILE);
		remote.take(new Answer(WORLD, TILE, 1, columns));
		var once = now(data -> data.get(TILE));
		assertNotNull(once);
		remote.take(answer(tile()));
		assertEquals(once, now(data -> data.get(TILE)));
	}

	/** Coarse tiles also follow from what the player has seen, which may be less than the server knows. */
	@Test
	void asksAgainForWhatHasChangedHere() throws InterruptedException {
		ask(SECOND, TILE);
		remote.take(answer(tile()));
		var other = tile();
		now(data -> {
			data.replace(TILE, other);
			return null;
		});
		assertArrayEquals(new int[] {NamedTile.of(other, biomes).version()}, ask(100 * SECOND, TILE).versions());
	}

	@Test
	void asksAgainAfterAWhile() throws InterruptedException {
		assertNotNull(ask(SECOND, TILE));
		remote.ask(LongArrayList.of(TILE), 30 * SECOND);
		now(data -> null);
		assertTrue(questions.isEmpty());
		assertNotNull(ask(70 * SECOND, TILE));
	}

	private boolean isAskedFor(long now) {
		remote.ask(LongArrayList.of(TILE), now);
		now(data -> null);
		return questions.poll() != null;
	}

	/** Right after somebody has come, the server only begins to read its world. */
	@Test
	void asksSoonForWhatNobodyKnew() {
		var nothing = new Answer(WORLD, TILE, 0, null);
		assertTrue(isAskedFor(10 * SECOND));
		remote.take(nothing);
		assertFalse(isAskedFor(11 * SECOND));
		assertTrue(isAskedFor(13 * SECOND));
		remote.take(nothing);
		assertFalse(isAskedFor(16 * SECOND));
		assertTrue(isAskedFor(18 * SECOND));
	}

	/** While the server reads its world, a coarse tile grows for a while. */
	@Test
	void asksSoonForWhatHasJustChanged() {
		assertTrue(isAskedFor(10 * SECOND));
		var answer = answer(tile());
		remote.take(answer);
		assertTrue(isAskedFor(13 * SECOND));
		long now = 13 * SECOND;
		for (int wait = 2; wait < 60; wait *= 2) {
			remote.take(new Answer(WORLD, TILE, answer.version(), null));
			assertFalse(isAskedFor(now + (wait - 1) * SECOND));
			now += (wait + 1) * SECOND;
			assertTrue(isAskedFor(now));
		}
		remote.take(answer(tile()));
		assertTrue(isAskedFor(now + 3 * SECOND));
	}

	@Test
	void neverWaitsLongerThanAMinute() {
		long now = SECOND;
		for (int i = 0; i < 100; i++) {
			assertTrue(isAskedFor(now));
			remote.take(new Answer(WORLD, TILE, 0, null));
			now += 61 * SECOND;
		}
	}
}
